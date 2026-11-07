package com.example.clms

import android.app.AlertDialog
import android.content.Context

class AlertDialogBuilder(
    val title: String,
    val message: String,
    val context: Context
) {
    fun createAlert() {
        val builder: AlertDialog.Builder = AlertDialog.Builder(context)
        builder
            .setMessage(message)
            .setTitle(title)

        val dialog: AlertDialog = builder.create()
        dialog.show()
    }
}