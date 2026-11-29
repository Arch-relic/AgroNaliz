package ru.fo6osik.workjournal

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

class SeasonMenuActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_season_menu)
        findViewById<Button>(R.id.buttonFieldWorks).setOnClickListener {
            startActivity(Intent(this, SeasonWorksActivity::class.java))
        }
        findViewById<Button>(R.id.buttonHarvest).setOnClickListener {
            startActivity(Intent(this, HarvestActivity::class.java))
        }
    }
}
