package ru.fo6osik.workjournal

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WarehouseActivity : AppCompatActivity() {
    private val dao by lazy { DatabaseProvider.getDatabase(applicationContext).warehouseDao() }
    private lateinit var container: LinearLayout
    private var items = emptyList<Warehouse>()
    private var generation = 0
    private val labels = listOf("Урожай", "Агрохимия", "ГСМ", "Семена", "Прочие материалы")
    private val icons = listOf(R.drawable.nav_wheat, R.drawable.warehouse_chemistry,
        R.drawable.warehouse_fuel, R.drawable.warehouse_seeds, R.drawable.warehouse_materials)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_warehouse)
        container = findViewById(R.id.warehousesContainer)
        findViewById<Button>(R.id.buttonAddWarehouse).setOnClickListener { showEditor(null) }
        container.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft && right > left) render()
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()

    private fun reload() {
        val request = ++generation
        lifecycleScope.launch {
            try {
                val result = dao.all()
                if (request != generation) return@launch
                items = result
                render()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { errorMessage() }
        }
    }

    private fun render() {
        container.removeAllViews()
        findViewById<View>(R.id.textEmptyWarehouses).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        if (container.width <= 0) return
        val columns = WarehouseRules.columns(items.size)
        val tileHeight = ((container.width - dp(12)) / 2).coerceAtLeast(dp(100))
        for (group in items.chunked(columns)) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
            }
            container.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
            group.forEachIndexed { index, item ->
                if (index > 0) row.addView(View(this), LinearLayout.LayoutParams(dp(12), 1))
                row.addView(card(item, columns == 1, tileHeight), LinearLayout.LayoutParams(0, -1, 1f))
            }
            if (columns == 2 && group.size == 1) {
                row.addView(View(this), LinearLayout.LayoutParams(dp(12), 1))
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
        }
    }

    private fun card(item: Warehouse, wide: Boolean, tileHeight: Int): View {
        val statusText = if (item.status == WarehouseRules.MAIN) "Основной" else "Запасной"
        val teal = Color.rgb(0, 133, 119)
        val shape = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.rgb(234, 234, 234))
            setStroke(dp(1), Color.rgb(209, 213, 211))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = tileHeight
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = RippleDrawable(ColorStateList.valueOf(0x22000000), shape, null)
            isClickable = true
            isFocusable = true
            setOnClickListener { showEditor(item) }
            setOnLongClickListener { confirmDelete(item); true }
        }
        val status = TextView(this).apply {
            text = statusText
            textSize = 12f
            setTextColor(if (item.status == WarehouseRules.MAIN) teal else Color.DKGRAY)
            gravity = Gravity.END
        }
        card.addView(status, LinearLayout.LayoutParams(-1, -2))
        val body = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
        }
        card.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        val title = TextView(this).apply {
            text = item.name
            textSize = if (wide) 20f else 16f
            setTextColor(Color.rgb(34, 34, 34))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = if (wide) Gravity.CENTER_VERTICAL or Gravity.START else Gravity.CENTER
            if (wide) setPadding(0, 0, dp(6), 0)
        }
        body.addView(title, if (wide) LinearLayout.LayoutParams(0, -2, 2f)
            else LinearLayout.LayoutParams(-1, -2))
        val marks = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (wide) Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
        }
        body.addView(marks, if (wide) LinearLayout.LayoutParams(0, -2, 1f)
            else LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val selected = labels.indices.filter { item.resources and (1 shl it) != 0 }
        selected.forEach { index ->
            val mark = AppCompatImageView(this).apply {
                setImageResource(icons[index])
                contentDescription = labels[index]
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                setPadding(dp(1), dp(1), dp(1), dp(1))
            }
            // Keep the first icon next to the title, rather than centering it in an empty third.
            val cardWidth = if (wide) container.width else (container.width - dp(12)) / 2
            val markWidth = if (wide) (cardWidth - dp(24)) / 3 else cardWidth - dp(24)
            val size = minOf(dp(22), (markWidth / selected.size).coerceAtLeast(1))
            marks.addView(mark, LinearLayout.LayoutParams(size, dp(22)))
        }
        card.addView(View(this), LinearLayout.LayoutParams(-1, dp(4)))
        return card
    }

    private fun showEditor(existing: Warehouse?) {
        val name = EditText(this).apply {
            hint = "Название склада"
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(WarehouseRules.MAX_NAME))
            setText(existing?.name.orEmpty())
        }
        val main = RadioButton(this).apply { id = View.generateViewId(); text = "Основной" }
        val reserve = RadioButton(this).apply { id = View.generateViewId(); text = "Запасной" }
        val status = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            addView(main); addView(reserve)
            check(if (existing?.status == WarehouseRules.RESERVE) reserve.id else main.id)
        }
        val checks = labels.mapIndexed { i, label ->
            CheckBox(this).apply { text = label; isChecked = ((existing?.resources ?: 0) and (1 shl i)) != 0 }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
            addView(name)
            addView(status)
            addView(TextView(this@WarehouseActivity).apply { text = "Ресурсы"; textSize = 16f })
            checks.forEach { addView(it) }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Добавить склад" else "Изменить склад")
            .setView(ScrollView(this).apply { addView(body) })
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить", null)
            .apply { if (existing != null) setNeutralButton("Удалить") { _, _ -> confirmDelete(existing) } }
            .create()
        dialog.setOnShowListener {
            val save = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            save.setOnClickListener {
                val value = name.text.toString().trim()
                if (value.isEmpty()) { name.error = "Введите название"; return@setOnClickListener }
                val mask = checks.indices.fold(0) { acc, i -> if (checks[i].isChecked) acc or (1 shl i) else acc }
                val type = if (status.checkedRadioButtonId == reserve.id) WarehouseRules.RESERVE else WarehouseRules.MAIN
                val item = existing?.copy(name = value, status = type, resources = mask)
                    ?: Warehouse(name = value, status = type, resources = mask)
                save.isEnabled = false
                lifecycleScope.launch {
                    try {
                        WarehouseRules.validate(item)
                        if (existing == null) dao.insert(item) else check(dao.update(item) == 1)
                        dialog.dismiss()
                        reload()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { save.isEnabled = true; errorMessage() }
                }
            }
        }
        dialog.show()
    }

    private fun confirmDelete(item: Warehouse) {
        AlertDialog.Builder(this).setTitle("Удалить склад?")
            .setMessage(item.name)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить") { _, _ ->
                lifecycleScope.launch {
                    try { dao.delete(item.uid); reload() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { errorMessage() }
                }
            }.show()
    }

    private fun errorMessage() {
        Toast.makeText(this, "Не удалось выполнить операцию со складом", Toast.LENGTH_LONG).show()
    }
}
