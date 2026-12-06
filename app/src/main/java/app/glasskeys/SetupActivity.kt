package app.glasskeys

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class SetupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(24), px(56), px(24), px(24))
            setBackgroundColor(Color.parseColor("#0E1014"))
        }

        root.addView(TextView(this).apply {
            text = "GlassKeys"
            textSize = 30f
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "Лёгкая стеклянная клавиатура: русский и английский, без подсказок."
            textSize = 15f
            setTextColor(Color.parseColor("#9AA3AE"))
            setPadding(0, px(8), 0, px(24))
        })

        fun button(title: String, onClick: () -> Unit) = Button(this).apply {
            text = title
            isAllCaps = false
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = px(12) }
        }

        root.addView(button("1. Включить клавиатуру") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(button("2. Выбрать GlassKeys") {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })

        root.addView(EditText(this).apply {
            hint = "Проверь печать здесь"
            setHintTextColor(Color.parseColor("#6B7480"))
            setTextColor(Color.WHITE)
            gravity = Gravity.TOP
            minLines = 3
        })

        setContentView(root)
    }
}
