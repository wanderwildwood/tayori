package com.fsck.k9.ui.managefolders

import android.app.AlarmManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.lifecycle.Lifecycle
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.TwoStatePreference
import androidx.recyclerview.widget.RecyclerView
import app.k9mail.legacy.ui.folder.FolderNameFormatter
import com.fsck.k9.ui.settings.ArmedPreference
import com.fsck.k9.fragment.ConfirmationDialogFragment.ConfirmationDialogFragmentListener
import com.fsck.k9.controller.push.PushNotSupportedNotes
import com.fsck.k9.ui.R
import com.fsck.k9.ui.base.livedata.observeNotNull
import com.fsck.k9.ui.settings.onClick
import com.fsck.k9.ui.settings.withoutIconSpace
import com.fsck.k9.view.turnsAPageOnSwipe
import com.takisoft.preferencex.PreferenceFragmentCompat
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.fsck.k9.ui.base.R as BaseR

class FolderSettingsFragment : PreferenceFragmentCompat(), ConfirmationDialogFragmentListener {
    private val viewModel: FolderSettingsViewModel by viewModel()
    private val pushNotSupportedNotes: PushNotSupportedNotes by inject()
    private val folderNameFormatter: FolderNameFormatter by inject()

    override fun onCreateRecyclerView(
        inflater: LayoutInflater,
        parent: ViewGroup,
        savedInstanceState: Bundle?,
    ): RecyclerView = super.onCreateRecyclerView(inflater, parent, savedInstanceState).apply {
        itemAnimator = null
        turnsAPageOnSwipe()
    }

    override fun onCreateAdapter(preferenceScreen: PreferenceScreen): RecyclerView.Adapter<*> {
        preferenceScreen.withoutIconSpace()
        return super.onCreateAdapter(preferenceScreen)
    }

    override fun onCreatePreferencesFix(savedInstanceState: Bundle?, rootKey: String?) {
        // Set empty preferences resource while data is being loaded
        setPreferencesFromResource(R.xml.empty_preferences, null)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val arguments = arguments ?: error("Arguments missing")
        val accountUuid = arguments.getString(EXTRA_ACCOUNT) ?: error("Missing argument '$EXTRA_ACCOUNT'")
        val folderId = arguments.getLong(EXTRA_FOLDER_ID)

        viewModel.getFolderSettingsLiveData(accountUuid, folderId)
            .observeNotNull(viewLifecycleOwner) { folderSettingsResult ->
                when (folderSettingsResult) {
                    is FolderNotFound -> navigateBack()
                    is FolderSettingsData -> {
                        initPreferences(folderSettingsResult)
                        if (!folderSettingsResult.folder.isLocalOnly) explainPush(accountUuid)
                    }
                }
            }

        viewModel.getActionEvents().observeNotNull(this) { handleActionEvents(it) }
    }

    override fun onResume() {
        super.onResume()
        // Back from the system's page, where alarms may have been allowed.
        updatePushAlarmLine()
    }

    private fun navigateBack() {
        findNavController().popBackStack()
    }

    private fun initPreferences(folderSettings: FolderSettingsData) {
        preferenceManager.preferenceDataStore = folderSettings.dataStore
        setPreferencesFromResource(R.xml.folder_settings_preferences, null)

        setCategoryTitle(folderSettings)
        if (viewModel.showClearFolderInMenu) {
            preferenceScreen.addPreference(
                ArmedPreference(
                    context = requireContext(),
                    restingTitle = getString(R.string.folder_settings_clear_local_folder_action),
                    armedTitle = getString(R.string.folder_settings_clear_local_folder_armed_action),
                    onConfirmed = { viewModel.onClearFolderConfirmation() },
                ).apply { order = Int.MAX_VALUE },
            )
        }
        setPreferenceVisibility(folderSettings)
    }

    private fun setCategoryTitle(folderSettings: FolderSettingsData) {
        val folderDisplayName = folderNameFormatter.displayName(folderSettings.folder)
        findPreference<Preference>(PREFERENCE_TOP_CATEGORY)!!.title = folderDisplayName
    }

    private fun handleActionEvents(action: Action) {
        when (action) {
            is Action.ShowClearFolderConfirmationDialog -> viewModel.onClearFolderConfirmation()
        }
    }

    private fun setPreferenceVisibility(folderSettings: FolderSettingsData) {
        if (folderSettings.folder.isLocalOnly) {
            requirePreference<Preference>(PREFERENCE_SYNC).isVisible = false
            requirePreference<Preference>(PREFERENCE_PUSH).isVisible = false
            requirePreference<Preference>(PREFERENCE_NOTIFICATIONS).isVisible = false
        }
    }

    /**
     * A server without IMAP IDLE turns push off for the whole account as soon as it is tried, so
     * the switch went back off with no word. Say why under it; switching it on tries once more.
     */
    private fun explainPush(accountUuid: String) {
        val push = requirePreference<Preference>(PREFERENCE_PUSH)
        if (pushNotSupportedNotes.isMarked(accountUuid)) {
            push.summary = getString(R.string.folder_settings_push_not_supported)
        }
        push.setOnPreferenceChangeListener { preference, newValue ->
            if (newValue == true) {
                pushNotSupportedNotes.clear(accountUuid)
                preference.summary = null
            }
            updatePushAlarmLine(isWanted = newValue == true)
            true
        }
        requirePreference<Preference>(PREFERENCE_PUSH_ALARM).onClick { openAlarmPermissionPage() }
        updatePushAlarmLine()
    }

    private fun isPushOn(): Boolean {
        val push = findPreference<TwoStatePreference>(PREFERENCE_PUSH) ?: return false
        return push.isVisible && push.isChecked
    }

    /**
     * Push stops for every account while the app may not set exact alarms, which newer Android
     * versions refuse until asked. Android 12 allows them from the start, so the line stays away there.
     */
    private fun updatePushAlarmLine(isWanted: Boolean = isPushOn()) {
        findPreference<Preference>(PREFERENCE_PUSH_ALARM)?.isVisible = isWanted && !canScheduleExactAlarms()
    }

    private fun canScheduleExactAlarms(): Boolean {
        val alarmManager = requireContext().getSystemService<AlarmManager>() ?: return true
        return AlarmManagerCompat.canScheduleExactAlarms(alarmManager)
    }

    private fun openAlarmPermissionPage() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${requireContext().packageName}".toUri()),
        )
    }

    override fun doPositiveClick(dialogId: Int) {
        when (dialogId) {
            DIALOG_CLEAR_FOLDER -> {
                viewModel.onClearFolderConfirmation()
            }
        }
    }

    override fun doNegativeClick(dialogId: Int) = Unit

    override fun dialogCancelled(dialogId: Int) = Unit

    private fun <T : Preference> requirePreference(key: String): T {
        return findPreference(key) ?: error("Preference '$key' not found")
    }

    companion object {
        const val EXTRA_ACCOUNT = "account"
        const val EXTRA_FOLDER_ID = "folderId"

        private const val DIALOG_CLEAR_FOLDER = 1
        private const val REQUEST_CLEAR_FOLDER = 1
        private const val TAG_CLEAR_FOLDER_CONFIRMATION = "clear_folder_confirmation"

        private const val PREFERENCE_TOP_CATEGORY = "folder_settings"
        private const val PREFERENCE_SYNC = "folder_settings_sync"
        private const val PREFERENCE_PUSH = "folder_settings_push"
        private const val PREFERENCE_PUSH_ALARM = "folder_settings_push_alarm"
        private const val PREFERENCE_NOTIFICATIONS = "folder_settings_notifications"
    }
}
