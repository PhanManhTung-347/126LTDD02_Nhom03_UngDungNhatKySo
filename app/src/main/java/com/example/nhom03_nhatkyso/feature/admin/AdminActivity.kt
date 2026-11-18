package com.example.nhom03_nhatkyso.feature.admin

import android.os.Bundle
import android.view.Gravity
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class AdminActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(
            TextView(this).apply {
                text = "Giao diện quản trị sẽ được bổ sung ở bước tiếp theo."
                gravity = Gravity.CENTER
                textSize = 16f
                setPadding(32, 32, 32, 32)
            }
        )
    }
}