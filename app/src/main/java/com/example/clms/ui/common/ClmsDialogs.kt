package com.example.clms.ui.common

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.domain.model.ChildProfile
import com.example.clms.domain.model.ClmsApiException
import com.example.clms.domain.model.ConnectionConfig
import com.example.clms.domain.model.CreateChildRequest
import com.example.clms.domain.model.DeviceRegisterRequest
import com.example.clms.domain.model.PairedDeviceSession
import com.example.clms.domain.model.RegisterRequest
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Shared Login-styled dialogs for alerts, parent registration, server configuration,
 * mandatory child-device registration, and parent-authorized unpairing.
 */
object ClmsDialogs {

    private val DEVICE_TYPE_OPTIONS = listOf("SMARTPHONE", "SMARTWATCH")
    private val BIRTH_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun showInfoDialog(context: Context, title: String, message: String) {
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    fun showConfirmDialog(
        context: Context,
        title: String,
        message: String,
        positiveLabel: String,
        onConfirm: () -> Unit
    ) {
        AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(positiveLabel) { _, _ -> onConfirm() }
            .show()
    }

    fun showBlockingErrorDialog(
        context: Context,
        title: String,
        message: String,
        positiveLabel: String,
        onRetry: () -> Unit,
        onExitApp: () -> Unit
    ) {
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message)
            .setCancelable(false)
            .setNegativeButton("Exit App") { d, _ ->
                d.dismiss()
                onExitApp()
            }
            .setPositiveButton(positiveLabel) { d, _ ->
                d.dismiss()
                onRetry()
            }
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnKeyListener { d, keyCode, _ ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                d.dismiss()
                onExitApp()
                true
            } else {
                false
            }
        }
        dialog.show()
    }

    fun showConnectionSettingsDialog(
        context: Context,
        sessionStore: SessionStore,
        apiClient: ClmsApiClient,
        scope: CoroutineScope,
        onSaved: (ConnectionConfig) -> Unit
    ) {
        val current = sessionStore.getConnectionConfig()
        val container = createDialogContainer(context)

        val etApiUrl = addLabeledInput(
            context,
            container,
            "Backend API URL (e.g. http://10.0.2.2:8000)",
            current.apiBaseUrl,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )

        container.addView(createLabel(context, "Quick Presets (Uvicorn 0.0.0.0:8000)"))
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (8 * context.resources.displayMetrics.density).toInt()
            }
        }
        val presets = listOf(
            "Emulator" to "http://10.0.2.2:8000",
            "Wi-Fi" to "http://192.168.1.8:8000",
            "USB" to "http://127.0.0.1:8000"
        )
        for ((label, url) in presets) {
            val btn = Button(context).apply {
                text = label
                textSize = 11f
                isAllCaps = false
                setOnClickListener { etApiUrl.setText(url) }
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    marginEnd = (4 * context.resources.displayMetrics.density).toInt()
                }
            }
            presetRow.addView(btn)
        }
        container.addView(presetRow)

        val etMqttHost = addLabeledInput(
            context,
            container,
            "MQTT Broker Host",
            current.mqttHost,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        val etMqttPort = addLabeledInput(
            context,
            container,
            "MQTT Port (8883 TLS / 1883 local)",
            current.mqttPort.toString(),
            InputType.TYPE_CLASS_NUMBER
        )
        val cbTls = CheckBox(context).apply {
            text = "Use TLS (emqxsl_ca.crt)"
            isChecked = current.mqttTls
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_primary))
        }
        container.addView(cbTls)

        val etMqttUser = addLabeledInput(
            context,
            container,
            "MQTT Username",
            current.mqttUsername,
            InputType.TYPE_CLASS_TEXT
        )
        val etMqttPass = addLabeledInput(
            context,
            container,
            "MQTT Password",
            current.mqttPassword,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val etHmac = addLabeledInput(
            context,
            container,
            "Optional HMAC Secret",
            current.telemetryHmacSecret,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )

        val tvHealthStatus = TextView(context).apply {
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_secondary))
        }
        container.addView(tvHealthStatus)

        val scrollWrapper = ScrollView(context).apply { addView(container) }
        val dialog = AlertDialog.Builder(context)
            .setTitle("Connection Settings")
            .setView(scrollWrapper)
            .setNeutralButton("Test Backend", null)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val candidate = readConfig(
                    current,
                    etApiUrl,
                    etMqttHost,
                    etMqttPort,
                    cbTls,
                    etMqttUser,
                    etMqttPass,
                    etHmac
                )
                sessionStore.saveConnectionConfig(candidate)
                tvHealthStatus.text = "Testing /health/ready..."
                scope.launch {
                    apiClient.checkHealthReady()
                        .onSuccess { health ->
                            tvHealthStatus.setTextColor(
                                ContextCompat.getColor(context, R.color.clms_success)
                            )
                            tvHealthStatus.text =
                                "Ready: MySQL=${health.mysql}, Store=${health.locationStore}"
                        }
                        .onFailure { err ->
                            tvHealthStatus.setTextColor(
                                ContextCompat.getColor(context, R.color.clms_danger)
                            )
                            tvHealthStatus.text = "Failed: ${err.message}"
                        }
                }
            }

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val updated = readConfig(
                    current,
                    etApiUrl,
                    etMqttHost,
                    etMqttPort,
                    cbTls,
                    etMqttUser,
                    etMqttPass,
                    etHmac
                )
                if (updated.apiBaseUrl.isBlank() || updated.mqttHost.isBlank()) {
                    Toast.makeText(
                        context,
                        "API URL and MQTT host cannot be empty",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                sessionStore.saveConnectionConfig(updated)
                onSaved(updated)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    fun showSignUpDialog(
        context: Context,
        apiClient: ClmsApiClient,
        scope: CoroutineScope,
        onRegistered: (username: String) -> Unit
    ) {
        val container = createDialogContainer(context)
        val etFullName = addLabeledInput(
            context,
            container,
            "Full Name *",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        )
        val etUsername = addLabeledInput(
            context,
            container,
            "Username * (min 3 chars)",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        )
        val etEmail = addLabeledInput(
            context,
            container,
            "Email (optional)",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        )
        val etPhone = addLabeledInput(
            context,
            container,
            "Phone Number (optional)",
            "",
            InputType.TYPE_CLASS_PHONE
        )
        val etPassword = addLabeledInput(
            context,
            container,
            "Password * (min 8 chars)",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val tvError = TextView(context).apply {
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.clms_danger))
            visibility = View.GONE
        }
        container.addView(tvError)

        val dialog = AlertDialog.Builder(context)
            .setTitle("Create Parent Account")
            .setView(ScrollView(context).apply { addView(container) })
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Sign Up", null)
            .create()

        dialog.setOnShowListener {
            val positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveBtn.setOnClickListener {
                val fullName = etFullName.text.toString().trim()
                val username = etUsername.text.toString().trim()
                val email = etEmail.text.toString().trim().ifEmpty { null }
                val phone = etPhone.text.toString().trim().ifEmpty { null }
                val password = etPassword.text.toString()

                if (fullName.isEmpty() || username.length < 3 || password.length < 8) {
                    tvError.visibility = View.VISIBLE
                    tvError.text = "Full name, username (>=3), and password (>=8) are required."
                    return@setOnClickListener
                }

                positiveBtn.isEnabled = false
                tvError.visibility = View.GONE
                scope.launch {
                    val result = apiClient.registerParent(
                        RegisterRequest(
                            username = username,
                            password = password,
                            email = email,
                            fullName = fullName,
                            phoneNumber = phone
                        )
                    )
                    positiveBtn.isEnabled = true
                    result.onSuccess { parent ->
                        Toast.makeText(
                            context,
                            "Account created for ${parent.username}",
                            Toast.LENGTH_SHORT
                        ).show()
                        onRegistered(parent.username)
                        dialog.dismiss()
                    }.onFailure { err ->
                        tvError.visibility = View.VISIBLE
                        tvError.text = err.message ?: "Registration failed"
                    }
                }
            }
        }
        dialog.show()
    }

    /**
     * Collects complete child profile & device registration metadata matching the CLMS MySQL schema.
     * When [mandatory] is true, cancelling/exiting triggers [onExitApp] so only registered devices
     * linked to a child can access the app.
     */
    fun showRegisterThisDeviceDialog(
        context: Context,
        sessionStore: SessionStore,
        apiClient: ClmsApiClient,
        existingChildren: List<ChildProfile>,
        scope: CoroutineScope,
        mandatory: Boolean = false,
        onExitApp: (() -> Unit)? = null,
        onSwitchAccount: (() -> Unit)? = null,
        onRegistered: (PairedDeviceSession) -> Unit
    ) {
        val accessToken = sessionStore.getValidAccessToken()
        val parent = sessionStore.getParentAccount()
        if (accessToken == null || parent == null) {
            if (mandatory && onExitApp != null) {
                showBlockingErrorDialog(
                    context = context,
                    title = "Parent Session Required",
                    message = "Sign in with your parent account and register this child device to use CLMS.",
                    positiveLabel = "Exit App",
                    onRetry = onExitApp,
                    onExitApp = onExitApp
                )
            } else {
                showInfoDialog(
                    context,
                    "Parent Session Expired",
                    "Please sign in again with your parent account to register this phone."
                )
            }
            return
        }

        val guardianChildren = existingChildren.filter { it.accessRole != "VIEWER" }
        val createNewFirst = guardianChildren.isEmpty()
        val childOptions = if (createNewFirst) {
            listOf("+ Create New Child Profile")
        } else {
            guardianChildren.map { "${it.fullName} (${it.childId.take(8)})" } +
                listOf("+ Create New Child Profile")
        }

        val container = createDialogContainer(context)
        if (mandatory) {
            val tvIntro = TextView(context).apply {
                text = "This device is not registered yet. Complete your child profile and device details below to activate monitoring. Exiting without registering will close the app."
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.clms_text_secondary))
                setPadding(0, 0, 0, 10)
            }
            container.addView(tvIntro)
        }

        val spinnerChild = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                childOptions
            )
        }
        container.addView(createLabel(context, "Child Profile *"))
        container.addView(spinnerChild)

        val newChildLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (createNewFirst) View.VISIBLE else View.GONE
        }
        val etChildName = addLabeledInput(
            context,
            newChildLayout,
            "Child Full Name *",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        )
        val etBirthDate = addLabeledInput(
            context,
            newChildLayout,
            "Birth Date (YYYY-MM-DD, optional — tap to pick)",
            "",
            InputType.TYPE_CLASS_DATETIME
        ).apply {
            setOnClickListener {
                val cal = Calendar.getInstance()
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
                    },
                    cal.get(Calendar.YEAR) - 8,
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                ).show()
            }
        }
        val etRelationship = addLabeledInput(
            context,
            newChildLayout,
            "Relationship * (e.g. PARENT)",
            "PARENT",
            InputType.TYPE_CLASS_TEXT
        )
        container.addView(newChildLayout)

        spinnerChild.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parentView: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                val isCreateNew = createNewFirst || position >= guardianChildren.size
                newChildLayout.visibility = if (isCreateNew) View.VISIBLE else View.GONE
            }

            override fun onNothingSelected(parentView: AdapterView<*>?) = Unit
        }

        container.addView(createLabel(context, "Device Type *"))
        val spinnerDeviceType = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                DEVICE_TYPE_OPTIONS
            )
        }
        container.addView(spinnerDeviceType)

        container.addView(createLabel(context, "Device Friendly Name *"))
        val etDeviceName = addLabeledInput(
            context,
            container,
            "e.g., Pixel 8 or Kid Smartwatch",
            sessionStore.defaultFriendlyDeviceName(),
            InputType.TYPE_CLASS_TEXT
        )

        val tvDeviceIdPreview = TextView(context).apply {
            val id = sessionStore.getOrCreateInstallationIdentifier()
            text = "Device Identifier: $id"
            textSize = 12f
            setPadding(0, 6, 0, 4)
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_secondary))
        }
        container.addView(tvDeviceIdPreview)

        val tvError = TextView(context).apply {
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.clms_danger))
            visibility = View.GONE
        }
        container.addView(tvError)

        val builder = AlertDialog.Builder(context)
            .setTitle("Complete Device & Child Registration")
            .setView(ScrollView(context).apply { addView(container) })
            .setCancelable(!mandatory)
            .setNegativeButton(if (mandatory) "Exit App" else "Cancel", null)
            .setPositiveButton("Register & Activate", null)

        if (mandatory && onSwitchAccount != null) {
            builder.setNeutralButton("Switch Account", null)
        }

        val dialog = builder.create()
        dialog.setCanceledOnTouchOutside(!mandatory)
        if (mandatory) {
            dialog.setOnKeyListener { d, keyCode, _ ->
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    sessionStore.clearPairedDevice()
                    d.dismiss()
                    onExitApp?.invoke()
                    true
                } else {
                    false
                }
            }
        }

        dialog.setOnShowListener {
            val btnNegative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            btnNegative.setOnClickListener {
                dialog.dismiss()
                if (mandatory) {
                    sessionStore.clearPairedDevice()
                    onExitApp?.invoke()
                }
            }

            if (mandatory && onSwitchAccount != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    sessionStore.clearAllAuthAndPairing()
                    dialog.dismiss()
                    onSwitchAccount.invoke()
                }
            }

            val btnRegister = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnRegister.setOnClickListener {
                val deviceName = etDeviceName.text.toString().trim()
                val selectedType =
                    DEVICE_TYPE_OPTIONS.getOrElse(spinnerDeviceType.selectedItemPosition) {
                        "SMARTPHONE"
                    }
                if (deviceName.isEmpty()) {
                    tvError.visibility = View.VISIBLE
                    tvError.text = "Device friendly name is required."
                    return@setOnClickListener
                }

                val selectedIdx = spinnerChild.selectedItemPosition
                val isCreatingChild = createNewFirst || selectedIdx >= guardianChildren.size
                val childNameInput = etChildName.text.toString().trim()
                val birthDateInput = etBirthDate.text.toString().trim().ifEmpty { null }
                val relationshipInput = etRelationship.text.toString().trim()

                if (isCreatingChild) {
                    if (childNameInput.isEmpty()) {
                        tvError.visibility = View.VISIBLE
                        tvError.text = "Child full name is required."
                        return@setOnClickListener
                    }
                    if (relationshipInput.isEmpty()) {
                        tvError.visibility = View.VISIBLE
                        tvError.text = "Relationship is required (e.g. PARENT)."
                        return@setOnClickListener
                    }
                    if (birthDateInput != null && !BIRTH_DATE_REGEX.matches(birthDateInput)) {
                        tvError.visibility = View.VISIBLE
                        tvError.text = "Birth date must use YYYY-MM-DD format."
                        return@setOnClickListener
                    }
                }

                btnRegister.isEnabled = false
                btnNegative.isEnabled = false
                tvError.visibility = View.GONE

                scope.launch {
                    val targetChildResult: Result<ChildProfile> = if (!isCreatingChild) {
                        Result.success(guardianChildren[selectedIdx])
                    } else {
                        apiClient.createChild(
                            accessToken,
                            CreateChildRequest(
                                fullName = childNameInput,
                                birthDate = birthDateInput,
                                relationshipType = relationshipInput
                            )
                        )
                    }

                    targetChildResult.onFailure { err ->
                        btnRegister.isEnabled = true
                        btnNegative.isEnabled = true
                        tvError.visibility = View.VISIBLE
                        tvError.text = err.message ?: "Unable to register child profile"
                    }.onSuccess { child ->
                        var identifier = sessionStore.getOrCreateInstallationIdentifier()
                        var regResult = apiClient.registerDevice(
                            accessToken,
                            child.childId,
                            DeviceRegisterRequest(
                                deviceType = selectedType,
                                deviceName = deviceName,
                                identifier = identifier
                            )
                        )
                        val apiError = regResult.exceptionOrNull() as? ClmsApiException
                        if (apiError?.errorCode == "DEVICE_ALREADY_REGISTERED") {
                            identifier = sessionStore.regenerateInstallationIdentifier()
                            regResult = apiClient.registerDevice(
                                accessToken,
                                child.childId,
                                DeviceRegisterRequest(
                                    deviceType = selectedType,
                                    deviceName = deviceName,
                                    identifier = identifier
                                )
                            )
                        }

                        btnRegister.isEnabled = true
                        btnNegative.isEnabled = true
                        regResult.onSuccess { registration ->
                            val resolvedChildId = registration.device.childId ?: child.childId
                            val session = PairedDeviceSession(
                                parentId = parent.parentId,
                                parentUsername = parent.username,
                                parentFullName = parent.fullName,
                                childId = resolvedChildId,
                                childFullName = child.fullName,
                                deviceId = registration.device.deviceId,
                                deviceType = registration.device.deviceType,
                                deviceName = registration.device.deviceName ?: deviceName,
                                deviceToken = registration.deviceToken,
                                deviceIdentifier = identifier
                            )
                            if (!session.isComplete()) {
                                tvError.visibility = View.VISIBLE
                                tvError.text = "Registration returned incomplete child/device data."
                                return@onSuccess
                            }
                            sessionStore.savePairedDevice(session)
                            Toast.makeText(
                                context,
                                "Registered ${session.deviceName} for ${child.fullName}",
                                Toast.LENGTH_SHORT
                            ).show()
                            dialog.dismiss()
                            onRegistered(session)
                        }.onFailure { err ->
                            tvError.visibility = View.VISIBLE
                            tvError.text = err.message ?: "Device registration failed"
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    fun showParentAuthUnpairDialog(
        context: Context,
        sessionStore: SessionStore,
        apiClient: ClmsApiClient,
        scope: CoroutineScope,
        onUnpaired: () -> Unit
    ) {
        val paired = sessionStore.getPairedDevice()
        val storedParent = sessionStore.getParentAccount()
        val defaultUsername = paired?.parentUsername
            ?: storedParent?.username
            ?: ""

        if (paired == null && defaultUsername.isEmpty()) {
            sessionStore.clearAllAuthAndPairing()
            onUnpaired()
            return
        }

        val container = createDialogContainer(context)
        val tvNote = TextView(context).apply {
            text = "Parent verification is required to unpair this child device and sign out."
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_secondary))
            setPadding(0, 0, 0, 12)
        }
        container.addView(tvNote)

        val etUsername = addLabeledInput(
            context,
            container,
            "Parent Username",
            defaultUsername,
            InputType.TYPE_CLASS_TEXT
        )
        val etPassword = addLabeledInput(
            context,
            container,
            "Parent Password",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val cbRevokeRemote = CheckBox(context).apply {
            text = "Also revoke device on backend server"
            isChecked = paired != null
            visibility = if (paired != null) View.VISIBLE else View.GONE
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_primary))
        }
        container.addView(cbRevokeRemote)

        val tvError = TextView(context).apply {
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.clms_danger))
            visibility = View.GONE
        }
        container.addView(tvError)

        val dialog = AlertDialog.Builder(context)
            .setTitle("Confirm Unpair & Logout")
            .setView(container)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Verify & Logout", null)
            .create()

        dialog.setOnShowListener {
            val btnConfirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnConfirm.setOnClickListener {
                val username = etUsername.text.toString().trim()
                val password = etPassword.text.toString()
                if (username.isEmpty() || password.isEmpty()) {
                    tvError.visibility = View.VISIBLE
                    tvError.text = "Parent username and password are required."
                    return@setOnClickListener
                }
                btnConfirm.isEnabled = false
                tvError.visibility = View.GONE
                scope.launch {
                    val authResult = apiClient.login(username, password)
                    authResult.onFailure { err ->
                        btnConfirm.isEnabled = true
                        tvError.visibility = View.VISIBLE
                        tvError.text = err.message ?: "Parent verification failed"
                    }.onSuccess { tokenResult ->
                        if (paired != null && cbRevokeRemote.isChecked) {
                            apiClient.revokeDeviceById(
                                accessToken = tokenResult.accessToken,
                                deviceId = paired.deviceId
                            )
                        }
                        sessionStore.clearAllAuthAndPairing()
                        btnConfirm.isEnabled = true
                        dialog.dismiss()
                        onUnpaired()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun readConfig(
        current: ConnectionConfig,
        etApiUrl: EditText,
        etMqttHost: EditText,
        etMqttPort: EditText,
        cbTls: CheckBox,
        etMqttUser: EditText,
        etMqttPass: EditText,
        etHmac: EditText
    ): ConnectionConfig {
        val port = etMqttPort.text.toString().toIntOrNull() ?: current.mqttPort
        return current.copy(
            apiBaseUrl = etApiUrl.text.toString().trim().trimEnd('/'),
            mqttHost = etMqttHost.text.toString().trim(),
            mqttPort = port,
            mqttTls = cbTls.isChecked,
            mqttUsername = etMqttUser.text.toString().trim(),
            mqttPassword = etMqttPass.text.toString(),
            telemetryHmacSecret = etHmac.text.toString().trim()
        )
    }

    private fun createDialogContainer(context: Context): LinearLayout {
        val pad = (20 * context.resources.displayMetrics.density).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            setBackgroundColor(Color.WHITE)
        }
    }

    private fun createLabel(context: Context, text: String): TextView {
        return TextView(context).apply {
            this.text = text
            textSize = 13f
            typeface = ResourcesCompat.getFont(context, R.font.inter_bold) ?: Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_primary))
            setPadding(0, 8, 0, 4)
        }
    }

    private fun addLabeledInput(
        context: Context,
        parent: LinearLayout,
        hintText: String,
        initialValue: String,
        inputTypeFlags: Int
    ): EditText {
        val density = context.resources.displayMetrics.density
        val heightPx = (48 * density).toInt()
        val padH = (12 * density).toInt()
        val marginBottom = (10 * density).toInt()

        val editText = EditText(context).apply {
            hint = hintText
            setText(initialValue)
            inputType = inputTypeFlags
            background = ContextCompat.getDrawable(context, R.drawable.boundingbox)
            typeface = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.DEFAULT
            setTextColor(ContextCompat.getColor(context, R.color.clms_text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.clms_hint))
            textSize = 15f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, 0, padH, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                heightPx
            ).apply {
                bottomMargin = marginBottom
            }
        }
        parent.addView(editText)
        return editText
    }
}
