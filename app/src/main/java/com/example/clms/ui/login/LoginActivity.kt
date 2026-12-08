package com.example.clms.ui.login

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.clms.R
import com.example.clms.data.local.SessionStore
import com.example.clms.data.remote.ClmsApiClient
import com.example.clms.databinding.ActivityLoginBinding
import com.example.clms.permission.PermissionHelper
import com.example.clms.ui.common.ClmsDialogs
import com.example.clms.ui.dashboard.DashboardActivity
import kotlinx.coroutines.launch

/**
 * Parent authentication screen for registering or signing into the CLMS system.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var sessionStore: SessionStore
    private lateinit var apiClient: ClmsApiClient

    private val permissionLauncher = PermissionHelper.registerPermissionLauncher(this) { _, _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionStore = SessionStore(this)
        apiClient = ClmsApiClient(baseUrlProvider = { sessionStore.getConnectionConfig().apiBaseUrl })

        if (sessionStore.getPairedDevice() != null || sessionStore.getValidAccessToken() != null) {
            navigateToDashboard()
            return
        }

        enableEdgeToEdge()
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        if (!PermissionHelper.hasLocationPermission(this)) {
            permissionLauncher.launch(PermissionHelper.requiredTrackingPermissions())
        }

        setupListeners()
    }

    private fun setupListeners() {
        binding.ibSettings.setOnClickListener {
            ClmsDialogs.showConnectionSettingsDialog(
                context = this,
                sessionStore = sessionStore,
                apiClient = apiClient,
                scope = lifecycleScope,
                onSaved = { }
            )
        }

        binding.btnLogin.setOnClickListener {
            attemptLogin()
        }

        binding.tvSignup.setOnClickListener {
            ClmsDialogs.showSignUpDialog(
                context = this,
                apiClient = apiClient,
                scope = lifecycleScope,
                onRegistered = { username ->
                    binding.etUsername.setText(username)
                    binding.etPassword.setText("")
                    binding.etPassword.requestFocus()
                }
            )
        }

        binding.tvForgot.setOnClickListener {
            ClmsDialogs.showInfoDialog(
                this,
                "Forgot Password",
                "Please ask your CLMS administrator or use the Parent Web Portal to reset " +
                    "your parent account password."
            )
        }

        binding.ibFacebook.setOnClickListener {
            ClmsDialogs.showInfoDialog(
                this,
                "Facebook Login",
                "Social login is not enabled for CLMS. Please sign in with your parent account."
            )
        }

        binding.ibGoogle.setOnClickListener {
            ClmsDialogs.showInfoDialog(
                this,
                "Google Login",
                "Social login is not enabled for CLMS. Please sign in with your parent account."
            )
        }

        binding.ibApple.setOnClickListener {
            ClmsDialogs.showInfoDialog(
                this,
                "Apple Login",
                "Social login is not enabled for CLMS. Please sign in with your parent account."
            )
        }
    }

    private fun attemptLogin() {
        val username = binding.etUsername.text.toString().trim()
        val password = binding.etPassword.text.toString()

        if (username.isEmpty() || password.isEmpty()) {
            ClmsDialogs.showInfoDialog(
                this,
                "Missing Credentials",
                "Please enter your parent username and password."
            )
            return
        }

        setLoading(true)
        lifecycleScope.launch {
            val result = apiClient.login(username, password)
            setLoading(false)
            result.onSuccess { authResult ->
                sessionStore.saveParentSession(authResult)
                navigateToDashboard()
            }.onFailure { error ->
                ClmsDialogs.showInfoDialog(
                    this@LoginActivity,
                    "Login Failed",
                    error.message ?: "Unable to connect to CLMS backend."
                )
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        binding.btnLogin.isEnabled = !isLoading
        binding.progressLogin.visibility = if (isLoading) View.VISIBLE else View.GONE
    }

    private fun navigateToDashboard() {
        val intent = Intent(this, DashboardActivity::class.java)
        startActivity(intent)
        finish()
    }
}
