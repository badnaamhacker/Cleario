package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.room.Room
import com.example.data.db.AppDatabase
import com.example.data.repository.ClearioRepository
import com.example.ui.ClearioViewModel
import com.example.ui.ClearioViewModelFactory
import androidx.lifecycle.ViewModelProvider
import com.example.ui.screens.ClearioAppScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val database by lazy {
        Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "cleario_database"
        )
        .fallbackToDestructiveMigration() // safeguard during development cycles
        .build()
    }

    private val repository by lazy {
        ClearioRepository(database.clearioDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val viewModel = ViewModelProvider(
            this,
            ClearioViewModelFactory(application, repository)
        )[ClearioViewModel::class.java]

        setContent {
            MyApplicationTheme {
                ClearioAppScreen(viewModel = viewModel)
            }
        }
    }
}
