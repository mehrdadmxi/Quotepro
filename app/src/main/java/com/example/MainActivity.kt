package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.di.QuoteProContainer
import com.example.ui.QuoteProApp
import com.example.ui.theme.QuoteProTheme

/**
 * اکتیویتی اصلی اپلیکیشن QuotePro با پشتیبانی Edge-to-Edge و پوسته راست‌به‌چپ فارسی.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        QuoteProContainer.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            QuoteProTheme {
                QuoteProApp()
            }
        }
    }
}
