package com.example.clms

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.clms.permission.LocationPermission

class MainActivity : AppCompatActivity() {

    lateinit var username: EditText
    lateinit var password: EditText
    lateinit var login: Button
    lateinit var forgotPassword: TextView
    lateinit var signup: TextView
    lateinit var facebook: ImageView
    lateinit var google: ImageView
    lateinit var apple: ImageView
    lateinit var alert: AlertDialogBuilder


    private val locationPermission = LocationPermission(this)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.login)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        locationPermission.requestPermission()
        username = findViewById(R.id.etUsername)
        password = findViewById(R.id.etPassword)
        login = findViewById(R.id.btnLogin)
        forgotPassword = findViewById(R.id.tvForgot)
        signup = findViewById(R.id.tvSignup)
        facebook = findViewById(R.id.ibFacebook)
        google = findViewById(R.id.ibGoogle)
        apple = findViewById(R.id.ibApple)

        login.setOnClickListener {
            val user = username.text.toString()
            val pass = password.text.toString()
            Log.i("MainActivity", "Username: $user - Password: $pass")
            val loginIntent = Intent(this, DeviceDashboard::class.java)
            startActivity(loginIntent)

        }
        facebook.setOnClickListener {
            alert = AlertDialogBuilder("Facebook Login","The function for this feature is not implemented yet. So please try another method", this)
            alert.createAlert()
        }
        google.setOnClickListener {
            alert = AlertDialogBuilder("Google Login","The function for this feature is not implemented yet. So please try another method", this)
            alert.createAlert()
        }
        apple.setOnClickListener {
            alert = AlertDialogBuilder("Apple Login","The function for this feature is not implemented yet. So please try another method", this)
            alert.createAlert()
        }
        signup.setOnClickListener {
            alert = AlertDialogBuilder("Signup","The function for this feature is not implemented yet. So please try another method", this)
            alert.createAlert()
        }
        forgotPassword.setOnClickListener {
            alert = AlertDialogBuilder("Forgot Password","The function for this feature is not implemented yet. So please try another method", this)
            alert.createAlert()
        }









    }

}