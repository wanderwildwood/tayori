package com.fsck.k9.controller;


import java.io.IOException;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLException;

import android.content.Context;
import net.thunderbird.core.android.account.LegacyAccountDto;
import net.thunderbird.core.featureflag.FeatureFlagProvider;
import net.thunderbird.core.featureflag.FeatureFlagResult.Disabled;
import app.k9mail.legacy.message.controller.SimpleMessagingListener;
import com.fsck.k9.K9;
import com.fsck.k9.K9RobolectricTest;
import com.fsck.k9.Preferences;
import com.fsck.k9.backend.BackendManager;
import com.fsck.k9.backend.api.Backend;
import com.fsck.k9.job.SendMailWorkerManager;
import com.fsck.k9.mail.AuthType;
import com.fsck.k9.mail.AuthenticationFailedException;
import com.fsck.k9.mail.CertificateChainException;
import com.fsck.k9.mail.CertificateValidationException;
import com.fsck.k9.mail.ConnectionSecurity;
import com.fsck.k9.mail.FetchProfile;
import net.thunderbird.core.common.mail.Flag;
import net.thunderbird.core.common.exception.MessagingException;
import com.fsck.k9.mail.ServerSettings;
import com.fsck.k9.mailstore.LocalFolder;
import com.fsck.k9.mailstore.LocalMessage;
import com.fsck.k9.mailstore.LocalStore;
import com.fsck.k9.mailstore.LocalStoreProvider;
import app.k9mail.legacy.mailstore.ListenableMessageStore;
import app.k9mail.legacy.mailstore.MessageStore;
import app.k9mail.legacy.mailstore.MessageStoreManager;
import com.fsck.k9.mailstore.OutboxState;
import com.fsck.k9.mailstore.OutboxStateRepository;
import com.fsck.k9.mailstore.SaveMessageDataCreator;
import com.fsck.k9.mailstore.SendState;
import com.fsck.k9.mailstore.SpecialLocalFoldersCreator;
import com.fsck.k9.notification.NotificationController;
import com.fsck.k9.notification.NotificationStrategy;
import net.thunderbird.core.common.mail.Protocols;
import net.thunderbird.core.logging.Logger;
import net.thunderbird.components.core.outcome.Outcome;
import net.thunderbird.feature.mail.message.list.LocalDeleteOperationDecider;
import net.thunderbird.feature.mail.folder.api.OutboxFolderManager;
import net.thunderbird.feature.mail.folder.api.OutboxFolderManagerKt;
import net.thunderbird.feature.mail.message.list.LocalMessageUidPrefixProvider;
import net.thunderbird.feature.notification.api.NotificationManager;
import net.thunderbird.feature.notification.testing.fake.FakeInAppOnlyNotification;
import net.thunderbird.feature.notification.testing.fake.FakeNotificationManager;
import net.thunderbird.legacy.core.StubLocalDeleteOperationDecider;
import net.thunderbird.legacy.core.mailstore.folder.FakeLocalMessageUidPrefixProvider;
import net.thunderbird.legacy.core.mailstore.folder.FakeOutboxFolderManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLog;

import static java.util.Collections.emptyList;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;


@SuppressWarnings("unchecked")
public class MessagingControllerTest extends K9RobolectricTest {
    private static final long FOLDER_ID = 23;
    private static final String FOLDER_NAME = "Folder";
    private static final long SENT_FOLDER_ID = 10;
    private static final int MAXIMUM_SMALL_MESSAGE_SIZE = 1000;

    private MessagingController controller;
    private LegacyAccountDto account;
    @Mock
    private BackendManager backendManager;
    @Mock
    private Backend backend;
    @Mock
    private LocalStoreProvider localStoreProvider;
    @Mock
    private MessageStoreManager messageStoreManager;
    @Mock
    private SaveMessageDataCreator saveMessageDataCreator;
    @Mock
    private SpecialLocalFoldersCreator specialLocalFoldersCreator;
    @Mock
    private SimpleMessagingListener listener;
    @Mock
    private LocalFolder localFolder;
    @Mock
    private LocalFolder sentFolder;
    @Mock
    private LocalStore localStore;
    @Mock
    private NotificationController notificationController;
    @Mock
    private NotificationStrategy notificationStrategy;
    @Mock
    private SendMailWorkerManager sendMailWorkerManager;
    private OutboxFolderManager fakeOutboxFolderManager;

    private Context appContext;
    private Set<Flag> reqFlags;
    private Set<Flag> forbiddenFlags;

    private List<String> remoteMessages;
    @Mock
    private LocalMessage localNewMessage1;
    @Mock
    private LocalMessage localNewMessage2;
    @Mock
    private LocalMessage localMessageToSend1;
    private OutboxStateRepository outboxStateRepository;
    private volatile boolean hasFetchedMessage = false;

    private Preferences preferences;
    private String accountUuid;
    private FeatureFlagProvider featureFlagProvider;

    @Mock
    private Logger syncLogger;

    @Before
    public void setUp() throws MessagingException {
        ShadowLog.stream = System.out;
        MockitoAnnotations.initMocks(this);
        appContext = RuntimeEnvironment.getApplication();

        preferences = Preferences.getPreferences();
        final LocalDeleteOperationDecider noOpLocalDeleteOperationDecider = new StubLocalDeleteOperationDecider();
        final LocalMessageUidPrefixProvider fakeLocalMessageUidPrefixProvider = new FakeLocalMessageUidPrefixProvider();
        featureFlagProvider = key -> Disabled.INSTANCE;

        final NotificationManager notificationManager = new FakeNotificationManager(
            notification -> Outcome.Companion.success(new FakeInAppOnlyNotification()),
            notification -> Outcome.Companion.success(new FakeInAppOnlyNotification()),
            id -> Outcome.Companion.success(new FakeInAppOnlyNotification())
        );

        fakeOutboxFolderManager = new FakeOutboxFolderManager(FOLDER_ID);

        controller = new MessagingController(
            appContext,
            notificationController,
            notificationStrategy,
            localStoreProvider,
            backendManager,
            preferences,
            messageStoreManager,
            saveMessageDataCreator,
            specialLocalFoldersCreator,
            noOpLocalDeleteOperationDecider,
            fakeLocalMessageUidPrefixProvider,
            Collections.<ControllerExtension>emptyList(),
            featureFlagProvider,
            syncLogger,
            notificationManager,
            fakeOutboxFolderManager,
            sendMailWorkerManager
        );

        configureAccount();
        configureBackendManager();
        configureLocalStore();
    }

    @After
    public void tearDown() throws Exception {
        removeAccountsFromPreferences();
        controller.stop();
        autoClose();
    }

    @Test
    public void clearFolderSynchronous_shouldOpenFolderForWriting() throws MessagingException {
        controller.clearFolderSynchronous(account, FOLDER_ID);

        verify(localFolder).open();
    }

    @Test
    public void clearFolderSynchronous_shouldClearAllMessagesInTheFolder() throws MessagingException {
        controller.clearFolderSynchronous(account, FOLDER_ID);

        verify(localFolder).clearAllMessages();
    }

    @Test
    public void refreshRemoteSynchronous_shouldCallBackend() throws MessagingException {
        controller.refreshFolderListSynchronous(account);

        verify(backend).refreshFolderList();
    }

    private void setupRemoteSearch() throws Exception {
        remoteMessages = new ArrayList<>();
        Collections.addAll(remoteMessages, "oldMessageUid", "newMessageUid1", "newMessageUid2");
        List<String> newRemoteMessages = new ArrayList<>();
        Collections.addAll(newRemoteMessages, "newMessageUid1", "newMessageUid2");

        when(localNewMessage1.getUid()).thenReturn("newMessageUid1");
        when(localNewMessage2.getUid()).thenReturn("newMessageUid2");
        when(backend.search(eq(FOLDER_NAME), anyString(), nullable(Set.class), nullable(Set.class), eq(false)))
            .thenReturn(remoteMessages);
        when(localFolder.extractNewMessages(ArgumentMatchers.<String>anyList())).thenReturn(newRemoteMessages);
        when(localFolder.getMessage("newMessageUid1")).thenReturn(localNewMessage1);
        when(localFolder.getMessage("newMessageUid2")).thenAnswer(
            new Answer<LocalMessage>() {
                @Override
                public LocalMessage answer(InvocationOnMock invocation) throws Throwable {
                    if(hasFetchedMessage) {
                        return localNewMessage2;
                    }
                    else
                        return null;
                }
            }
        );
        doAnswer((Answer<Void>) invocation -> {
            hasFetchedMessage = true;
            return null;
        }).when(backend).downloadMessageStructure(eq(FOLDER_NAME), eq("newMessageUid2"));
        reqFlags = Collections.singleton(Flag.ANSWERED);
        forbiddenFlags = Collections.singleton(Flag.DELETED);

        account.setRemoteSearchNumResults(50);
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldNotifyStartedListingRemoteMessages() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(listener).remoteSearchStarted(FOLDER_ID);
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldQueryRemoteFolder() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(backend).search(FOLDER_NAME, "query", reqFlags, forbiddenFlags, false);
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldAskLocalFolderToDetermineNewMessages() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(localFolder).extractNewMessages(remoteMessages);
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldTryAndGetNewMessages() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(localFolder).getMessage("newMessageUid1");
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldNotTryAndGetOldMessages() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(localFolder, never()).getMessage("oldMessageUid");
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldFetchNewMessages() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(backend).downloadMessageStructure(eq(FOLDER_NAME), eq("newMessageUid2"));
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldNotFetchExistingMessages() throws Exception {
        setupRemoteSearch();

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(backend, never()).downloadMessageStructure(eq(FOLDER_NAME), eq("newMessageUid1"));
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldNotifyOnFailure() throws Exception {
        setupRemoteSearch();
        when(backend.search(anyString(), anyString(), nullable(Set.class), nullable(Set.class), eq(false)))
            .thenThrow(new MessagingException("Test"));

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(listener).remoteSearchFailed(null, "Test");
    }

    @Test
    public void searchRemoteMessagesSynchronous_shouldNotifyOnFinish() throws Exception {
        setupRemoteSearch();
        when(backend.search(anyString(), nullable(String.class), nullable(Set.class), nullable(Set.class), eq(false)))
            .thenThrow(new MessagingException("Test"));

        controller.searchRemoteMessagesSynchronous(accountUuid, FOLDER_ID, "query", reqFlags, forbiddenFlags, listener);

        verify(listener).remoteSearchFinished(FOLDER_ID, 0, 50, Collections.<String>emptyList());
    }

    @Test
    public void sendPendingMessagesSynchronous_withNonExistentOutbox_shouldNotStartSync() throws MessagingException {
        when(localFolder.exists()).thenReturn(false);
        controller.addListener(listener);

        controller.sendPendingMessagesSynchronous(account);

        verifyNoMoreInteractions(listener);
    }

    @Test
    public void sendPendingMessagesSynchronous_shouldSetProgress() throws MessagingException {
        setupAccountWithMessageToSend();

        controller.sendPendingMessagesSynchronous(account);

        verify(listener).synchronizeMailboxProgress(account, FOLDER_ID, 0, 1);
    }

    @Test
    public void sendPendingMessagesSynchronous_shouldSendMessageUsingTransport() throws MessagingException {
        setupAccountWithMessageToSend();

        controller.sendPendingMessagesSynchronous(account);

        verify(backend).sendMessage(localMessageToSend1);
    }

    @Test
    public void sendPendingMessagesSynchronous_shouldSetAndRemoveSendInProgressFlag() throws MessagingException {
        setupAccountWithMessageToSend();

        controller.sendPendingMessagesSynchronous(account);

        InOrder ordering = inOrder(localMessageToSend1, backend);
        ordering.verify(localMessageToSend1).setFlag(Flag.X_SEND_IN_PROGRESS, true);
        ordering.verify(backend).sendMessage(localMessageToSend1);
        ordering.verify(localMessageToSend1).setFlag(Flag.X_SEND_IN_PROGRESS, false);
    }

    @Test
    public void sendPendingMessagesSynchronous_shouldMarkSentMessageAsSeen() throws MessagingException {
        setupAccountWithMessageToSend();

        controller.sendPendingMessagesSynchronous(account);

        verify(localMessageToSend1).setFlag(Flag.SEEN, true);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenMessageSentSuccesfully_shouldUpdateProgress() throws MessagingException {
        setupAccountWithMessageToSend();

        controller.sendPendingMessagesSynchronous(account);

        verify(listener).synchronizeMailboxProgress(account, FOLDER_ID, 1, 1);
    }

    @Test
    public void sendPendingMessagesSynchronous_shouldUpdateProgress() throws MessagingException {
        setupAccountWithMessageToSend();

        controller.sendPendingMessagesSynchronous(account);

        verify(listener).synchronizeMailboxProgress(account, FOLDER_ID, 1, 1);
    }

    @Test
    public void sendPendingMessagesSynchronous_withAuthenticationFailure_shouldNotify() throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new AuthenticationFailedException("Test")).when(backend).sendMessage(localMessageToSend1);

        controller.sendPendingMessagesSynchronous(account);

        verify(notificationController).showAuthenticationErrorNotification(account, false);
    }

    @Test
    public void sendPendingMessagesSynchronous_withCertificateFailure_shouldNotify() throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new CertificateValidationException(emptyList(), new CertificateChainException("", null, null)))
            .when(backend).sendMessage(localMessageToSend1);

        controller.sendPendingMessagesSynchronous(account);

        verify(notificationController).showCertificateErrorNotification(account, false);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenMessageCannotBeRead_shouldKeepTheReason() throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new MessagingException("Parent part not found")).when(localFolder).fetch(
            ArgumentMatchers.anyList(), ArgumentMatchers.any(FetchProfile.class), ArgumentMatchers.any());

        controller.sendPendingMessagesSynchronous(account);

        verify(outboxStateRepository).setLastError(42L, "Parent part not found");
        verify(backend, never()).sendMessage(localMessageToSend1);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenReadingOneMessageThrowsAnError_shouldKeepTheReasonAndSendTheNext()
        throws MessagingException {
        setupAccountWithMessageToSend();
        when(localFolder.getMessages()).thenReturn(Arrays.asList(localMessageToSend1, localNewMessage1));
        when(localNewMessage1.getUid()).thenReturn("localMessageToSend2");
        when(localNewMessage1.getDatabaseId()).thenReturn(43L);
        when(localNewMessage1.getHeader(K9.IDENTITY_HEADER)).thenReturn(new String[]{});
        when(outboxStateRepository.getOrCreateOutboxState(43L))
            .thenReturn(new OutboxState(SendState.READY, 0, null, 0));
        doThrow(new AssertionError("Invalid header")).when(localFolder).fetch(
            eq(Collections.singletonList(localMessageToSend1)), ArgumentMatchers.any(FetchProfile.class),
            ArgumentMatchers.any());

        controller.sendPendingMessagesSynchronous(account);

        verify(outboxStateRepository).setLastError(42L, "AssertionError: Invalid header");
        verify(backend, never()).sendMessage(localMessageToSend1);
        verify(backend).sendMessage(localNewMessage1);
    }

    @Test
    public void sendPendingMessagesSynchronous_withMessageMarkedAsDraft_shouldKeepTheReason()
        throws MessagingException {
        setupAccountWithMessageToSend();
        when(localMessageToSend1.isSet(Flag.DRAFT)).thenReturn(true);

        controller.sendPendingMessagesSynchronous(account);

        verify(outboxStateRepository).setLastError(42L, OutboxStateRepository.DRAFT_NOT_SENT);
        verify(backend, never()).sendMessage(localMessageToSend1);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenServerRefusesMessage_shouldKeepTheReason()
        throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new MessagingException("554 5.7.1 Message rejected", true))
            .when(backend).sendMessage(localMessageToSend1);

        controller.sendPendingMessagesSynchronous(account);

        verify(outboxStateRepository).setLastError(42L, "554 5.7.1 Message rejected");
        verify(outboxStateRepository).setSendAttemptError(42L, "554 5.7.1 Message rejected");
    }

    @Test
    public void sendPendingMessagesSynchronous_whenSentMessageCannotBeFiled_shouldKeepItSentAndNeverSendItAgain()
        throws MessagingException {
        setupAccountWithMessageToSend();
        MessageStore messageStore = setupSentFolder(true);
        AtomicReference<OutboxState> state = new AtomicReference<>(new OutboxState(SendState.READY, 0, null, 0));
        when(outboxStateRepository.getOrCreateOutboxState(42L)).thenAnswer(invocation -> state.get());
        doAnswer((Answer<Void>) invocation -> {
            state.set(new OutboxState(SendState.SENT, 1, null, 0));
            return null;
        }).when(outboxStateRepository).setSent(42L);
        when(messageStore.moveMessage(42L, SENT_FOLDER_ID))
            .thenThrow(new IllegalStateException("Couldn't move message"))
            .thenReturn(99L);

        controller.sendPendingMessagesSynchronous(account);

        InOrder ordering = inOrder(backend, outboxStateRepository, messageStore);
        ordering.verify(backend).sendMessage(localMessageToSend1);
        ordering.verify(outboxStateRepository).setSent(42L);
        ordering.verify(messageStore).moveMessage(42L, SENT_FOLDER_ID);
        verify(outboxStateRepository).setLastError(42L, "IllegalStateException: Couldn't move message");
        verify(outboxStateRepository, never()).removeOutboxState(42L);
        verify(outboxStateRepository, never()).decrementSendAttempts(42L);
        verify(outboxStateRepository, never()).setSendAttemptsExceeded(42L);
        verify(outboxStateRepository, never()).setSendAttemptError(eq(42L), anyString());
        verify(localMessageToSend1, never()).setFlag(Flag.X_SEND_FAILED, true);
        verify(notificationController, never()).showSendFailedNotification(eq(account), ArgumentMatchers.any());

        controller.sendPendingMessagesSynchronous(account);

        verify(backend, times(1)).sendMessage(localMessageToSend1);
        verify(outboxStateRepository, times(1)).incrementSendAttempts(42L);
        verify(messageStore, times(2)).moveMessage(42L, SENT_FOLDER_ID);
        verify(outboxStateRepository).removeOutboxState(42L);
    }

    @Test
    public void sendPendingMessagesSynchronous_withMessageSentBefore_shouldOnlyFileIt() throws MessagingException {
        setupAccountWithMessageToSend();
        MessageStore messageStore = setupSentFolder(true);
        when(outboxStateRepository.getOrCreateOutboxState(42L))
            .thenReturn(new OutboxState(SendState.SENT, 1, "Couldn't move message", 1000L));
        when(messageStore.moveMessage(42L, SENT_FOLDER_ID)).thenReturn(99L);

        controller.sendPendingMessagesSynchronous(account);

        verify(backend, never()).sendMessage(localMessageToSend1);
        verify(outboxStateRepository, never()).incrementSendAttempts(42L);
        verify(messageStore).moveMessage(42L, SENT_FOLDER_ID);
        verify(outboxStateRepository).removeOutboxState(42L);
        verify(notificationController, never()).showSendFailedNotification(eq(account), ArgumentMatchers.any());
        verify(notificationController).clearSendFailedNotification(account);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenSendFails_shouldNotMarkItSentAndTryItAgain()
        throws MessagingException {
        setupAccountWithMessageToSend();
        MessageStore messageStore = setupSentFolder(true);
        doThrow(new MessagingException("Read timed out")).when(backend).sendMessage(localMessageToSend1);

        controller.sendPendingMessagesSynchronous(account);
        controller.sendPendingMessagesSynchronous(account);

        verify(backend, times(2)).sendMessage(localMessageToSend1);
        verify(outboxStateRepository, never()).setSent(42L);
        verify(outboxStateRepository, times(2)).setLastError(42L, "Read timed out");
        verify(messageStore, never()).moveMessage(42L, SENT_FOLDER_ID);
        verify(outboxStateRepository, never()).removeOutboxState(42L);
        verify(notificationController, times(2)).showSendFailedNotification(eq(account), ArgumentMatchers.any());
    }

    @Test
    public void sendPendingMessagesSynchronous_withSentFolderGone_shouldTakeSentMessageOutOfOutbox()
        throws MessagingException {
        setupAccountWithMessageToSend();
        MessageStore messageStore = setupSentFolder(false);

        controller.sendPendingMessagesSynchronous(account);

        InOrder ordering = inOrder(outboxStateRepository, localMessageToSend1);
        ordering.verify(outboxStateRepository).setSent(42L);
        ordering.verify(localMessageToSend1).destroy();
        ordering.verify(outboxStateRepository).removeOutboxState(42L);
        verify(messageStore, never()).moveMessage(42L, SENT_FOLDER_ID);
    }

    @Test
    public void sendPendingMessagesSynchronous_withAccountNotKeepingSentMail_shouldTakeSentMessageOutOfOutbox()
        throws MessagingException {
        setupAccountWithMessageToSend();
        MessageStore messageStore = setupSentFolder(true);
        account.setUploadSentMessages(false);

        controller.sendPendingMessagesSynchronous(account);

        verify(outboxStateRepository).setSent(42L);
        verify(localMessageToSend1).destroy();
        verify(outboxStateRepository).removeOutboxState(42L);
        verify(messageStore, never()).moveMessage(42L, SENT_FOLDER_ID);
    }

    private MessageStore setupSentFolder(boolean sentFolderExists) throws MessagingException {
        account.setUploadSentMessages(true);
        when(sentFolder.exists()).thenReturn(sentFolderExists);
        when(sentFolder.isLocalOnly()).thenReturn(true);
        ListenableMessageStore messageStore = mock(ListenableMessageStore.class);
        when(messageStoreManager.getMessageStore(account)).thenReturn(messageStore);
        return messageStore;
    }

    @Test
    public void sendPendingMessagesSynchronous_whenConnectionFailsBeforeMessageIsOut_shouldReportIt()
        throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new MessagingException("Unable to send message", false, new SocketException("Connection reset")))
            .when(backend).sendMessage(localMessageToSend1);

        assertTrue(controller.sendPendingMessagesSynchronous(account));

        verify(outboxStateRepository).incrementSendAttempts(42L);
        verify(outboxStateRepository, never()).setSendAttemptsExceeded(42L);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenTlsHandshakeIsCutOff_shouldReportIt() throws MessagingException {
        setupAccountWithMessageToSend();
        doAnswer(invocation -> {
            throw new SSLException("Connection closed by peer");
        }).when(backend).sendMessage(localMessageToSend1);

        assertTrue(controller.sendPendingMessagesSynchronous(account));
    }

    @Test
    public void sendPendingMessagesSynchronous_whenConnectionFailsAfterWholeMessage_shouldNotAskForAnotherTry()
        throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new MessagingException("Unable to send message", true, new SocketException("Connection reset")))
            .when(backend).sendMessage(localMessageToSend1);

        assertFalse(controller.sendPendingMessagesSynchronous(account));

        verify(outboxStateRepository).setSendAttemptError(42L, OutboxStateRepository.MAY_HAVE_BEEN_SENT);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenConnectionFailsOnLastAttempt_shouldNotAskForAnotherTry()
        throws MessagingException {
        setupAccountWithMessageToSend();
        when(outboxStateRepository.getOrCreateOutboxState(42L))
            .thenReturn(new OutboxState(SendState.READY, K9.MAX_SEND_ATTEMPTS - 1, null, 0));
        doThrow(new MessagingException("Unable to send message", false, new SocketException("Connection reset")))
            .when(backend).sendMessage(localMessageToSend1);

        assertFalse(controller.sendPendingMessagesSynchronous(account));

        verify(outboxStateRepository).setSendAttemptsExceeded(42L);
    }

    @Test
    public void sendPendingMessagesSynchronous_whenFailureIsNotTheConnection_shouldNotAskForAnotherTry()
        throws MessagingException {
        setupAccountWithMessageToSend();
        doThrow(new MessagingException("451 Try again later"))
            .doThrow(new AuthenticationFailedException("Test", new IOException("Test")))
            .doThrow(new CertificateValidationException(emptyList(), new SSLException("Test")))
            .when(backend).sendMessage(localMessageToSend1);

        assertFalse(controller.sendPendingMessagesSynchronous(account));
        assertFalse(controller.sendPendingMessagesSynchronous(account));
        assertFalse(controller.sendPendingMessagesSynchronous(account));

        verify(backend, times(3)).sendMessage(localMessageToSend1);
    }

    @Test
    public void finishPendingSends_afterMessageWasSent_shouldNotSendAgain() throws MessagingException {
        setupAccountWithMessageToSend();
        OutboxFolderManagerKt.getOutboxFolderIdSync(fakeOutboxFolderManager, accountUuid, true);

        controller.sendPendingMessages(account, null);
        boolean first = controller.finishPendingSends(account, () -> false);
        boolean second = controller.finishPendingSends(account, () -> false);

        assertTrue(first);
        assertTrue(second);
        verify(backend, times(1)).sendMessage(localMessageToSend1);
    }

    @Test
    public void finishPendingSends_afterConnectionFailed_shouldSendOnceMore() throws MessagingException {
        setupAccountWithMessageToSend();
        OutboxFolderManagerKt.getOutboxFolderIdSync(fakeOutboxFolderManager, accountUuid, true);
        doThrow(new MessagingException("Unable to send message", false, new SocketException("Connection reset")))
            .doNothing().when(backend).sendMessage(localMessageToSend1);

        controller.sendPendingMessages(account, null);
        // False if it only waited for the first try, true if that was over and it made the second one itself.
        boolean done = controller.finishPendingSends(account, () -> false)
            || controller.finishPendingSends(account, () -> false);

        assertTrue(done);
        verify(backend, times(2)).sendMessage(localMessageToSend1);
    }

    @Test
    public void finishPendingSends_afterConnectionFailedWithWholeMessageOut_shouldNotSendAgain()
        throws MessagingException {
        setupAccountWithMessageToSend();
        OutboxFolderManagerKt.getOutboxFolderIdSync(fakeOutboxFolderManager, accountUuid, true);
        doThrow(new MessagingException("Unable to send message", true, new SocketException("Connection reset")))
            .when(backend).sendMessage(localMessageToSend1);

        controller.sendPendingMessages(account, null);
        boolean first = controller.finishPendingSends(account, () -> false);
        boolean second = controller.finishPendingSends(account, () -> false);

        assertTrue(first);
        assertTrue(second);
        verify(backend, times(1)).sendMessage(localMessageToSend1);
    }

    private void setupAccountWithMessageToSend() throws MessagingException {
        account.setSentFolderId(SENT_FOLDER_ID);
        when(localStore.getFolder(SENT_FOLDER_ID)).thenReturn(sentFolder);
        when(sentFolder.getDatabaseId()).thenReturn(SENT_FOLDER_ID);
        when(localFolder.exists()).thenReturn(true);
        when(localFolder.getMessages()).thenReturn(Collections.singletonList(localMessageToSend1));
        when(localMessageToSend1.getUid()).thenReturn("localMessageToSend1");
        when(localMessageToSend1.getDatabaseId()).thenReturn(42L);
        when(localMessageToSend1.getHeader(K9.IDENTITY_HEADER)).thenReturn(new String[]{});

        OutboxState outboxState = new OutboxState(SendState.READY, 0, null, 0);
        outboxStateRepository = mock(OutboxStateRepository.class);
        when(outboxStateRepository.getOrCreateOutboxState(42L)).thenReturn(outboxState);

        when(localStore.getOutboxStateRepository()).thenReturn(outboxStateRepository);
        controller.addListener(listener);
    }

    private void configureBackendManager() {
        when(backendManager.getBackend(account.getUuid())).thenReturn(backend);
    }

    private void configureAccount() {
        account = preferences.newAccount();
        accountUuid = account.getUuid();

        account.setIncomingServerSettings(new ServerSettings(Protocols.IMAP, "host", 993,
            ConnectionSecurity.SSL_TLS_REQUIRED, AuthType.PLAIN, "username", "password", null));
        account.setOutgoingServerSettings(new ServerSettings(Protocols.SMTP, "host", 465,
            ConnectionSecurity.SSL_TLS_REQUIRED, AuthType.PLAIN, "username", "password", null));
        account.setMaximumAutoDownloadMessageSize(MAXIMUM_SMALL_MESSAGE_SIZE);
        account.setEmail("user@host.com");
    }

    private void configureLocalStore() throws MessagingException {
        when(localStore.getFolder(FOLDER_NAME)).thenReturn(localFolder);
        when(localStore.getFolder(FOLDER_ID)).thenReturn(localFolder);
        when(localFolder.exists()).thenReturn(true);
        when(localFolder.getDatabaseId()).thenReturn(FOLDER_ID);
        when(localFolder.getServerId()).thenReturn(FOLDER_NAME);
        when(localStore.getPersonalNamespaces(false)).thenReturn(Collections.singletonList(localFolder));
        when(localStoreProvider.getInstance(account)).thenReturn(localStore);
    }

    private void removeAccountsFromPreferences() {
        preferences.clearAccounts();
    }
}
