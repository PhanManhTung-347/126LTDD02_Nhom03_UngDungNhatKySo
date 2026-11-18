package com.example.nhom03_nhatkyso

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.nhom03_nhatkyso.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val main = binding.root

        ViewCompat.setOnApplyWindowInsetsListener(main) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

            view.setPadding(
                bars.left,
                bars.top,
                bars.right,
                bars.bottom
            )

            WindowInsetsCompat.Builder(insets)
                .setInsets(
                    WindowInsetsCompat.Type.systemBars(),
                    Insets.NONE
                )
                .build()
        }

        ViewCompat.requestApplyInsets(main)

        val session =
            (application as NhatKySoApplication).container.session

        if (savedInstanceState == null && session != null) {
            val host = supportFragmentManager
                .findFragmentById(R.id.nav_host_root) as NavHostFragment

            host.navController.navigate(
                R.id.userShellFragment,
                null,
                NavOptions.Builder()
                    .setPopUpTo(R.id.nav_root, false)
                    .setLaunchSingleTop(true)
                    .build()
            )
        }
    }
}