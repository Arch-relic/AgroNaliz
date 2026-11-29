package ru.fo6osik.workjournal

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.content.Intent
import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.net.Uri
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.RadioButton
import android.widget.RadioGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class FieldsActivity : AppCompatActivity() {

    private lateinit var fieldsContainer: LinearLayout
    private lateinit var textEmptyFields: TextView
    private val imageDao by lazy { database.fieldImageDao() }
    private var pendingImageFieldId = 0
    private var loadGeneration = 0
    private companion object { const val PICK_IMAGE = 4101 }

    private val database by lazy {
        DatabaseProvider.getDatabase(
            applicationContext
        )
    }

    private val fieldDao by lazy {
        database.fieldDao()
    }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(savedInstanceState)
        pendingImageFieldId = savedInstanceState?.getInt("pendingImageFieldId") ?: 0

        setContentView(
            R.layout.activity_fields
        )

        fieldsContainer =
            findViewById(
                R.id.fieldsContainer
            )

        textEmptyFields =
            findViewById(
                R.id.textEmptyFields
            )

        findViewById<Button>(
            R.id.buttonAddField
        ).setOnClickListener {
            showFieldDialog()
        }

        loadFields()
    }

    override fun onResume() {
        super.onResume()
        loadFields()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("pendingImageFieldId", pendingImageFieldId)
        super.onSaveInstanceState(outState)
    }

    private fun loadFields() {
        val generation = ++loadGeneration
        lifecycleScope.launch {

            val fields =
                fieldDao.getActiveFields()
            val withImages = imageDao.fieldIds().toSet()
            if (generation != loadGeneration) return@launch
            fieldsContainer.removeAllViews()

            textEmptyFields.visibility =
                if (fields.isEmpty()) {
                    View.VISIBLE
                } else {
                    View.GONE
                }

            fields.forEach { field ->
                addFieldCard(field, field.id in withImages)
            }
        }
    }

    private fun addFieldCard(
        field: FieldEntity,
        hasImage: Boolean
    ) {

        val density =
            resources.displayMetrics.density

        val card =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                setPadding(
                    (16 * density).toInt(),
                    (14 * density).toInt(),
                    (16 * density).toInt(),
                    (14 * density).toInt()
                )

                val backgroundDrawable =
                    GradientDrawable().apply {

                        cornerRadius =
                            18 * density

                        setColor(
                            Color.rgb(
                                35,
                                35,
                                35
                            )
                        )

                        setStroke(
                            (1 * density).toInt(),
                            Color.rgb(
                                80,
                                80,
                                80
                            )
                        )
                    }

                background =
                    backgroundDrawable

                isClickable = true
                isFocusable = true
            }

        val title =
            TextView(this).apply {

                text = field.name

                textSize = 20f

                setTextColor(
                    Color.WHITE
                )
            }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (!hasImage) {
            header.addView(fieldAction(R.drawable.ic_field_add_image, "Добавить изображение") {
                pickImage(field)
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        val edit = fieldAction(R.drawable.ic_field_edit, "Изменить поле") { }
        edit.setOnClickListener { showFieldMenu(edit, field, hasImage) }
        header.addView(edit, LinearLayout.LayoutParams(dp(48), dp(48)))
        card.addView(header)

        field.areaHa?.let { area ->

            val areaText =
                TextView(this).apply {

                    text =
                        "Площадь: " +
                        formatArea(area) +
                        " га"

                    textSize = 16f

                    setTextColor(
                        Color.LTGRAY
                    )

                    setPadding(
                        0,
                        (6 * density).toInt(),
                        0,
                        0
                    )
                }

            card.addView(areaText)
        }

        if (
            !field.location.isNullOrBlank()
        ) {

            val locationText =
                TextView(this).apply {

                    text =
                        "Местоположение: " +
                        field.location

                    textSize = 15f

                    setTextColor(
                        Color.LTGRAY
                    )

                    setPadding(
                        0,
                        (4 * density).toInt(),
                        0,
                        0
                    )
                }

            card.addView(
                locationText
            )
        }

        if (hasImage) {
            val photo = SquareFieldImageView(this).apply {
                contentDescription = "Изображение поля ${field.name}"
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(FieldImageCodec.BACKGROUND)
                }
                clipToOutline = true
                setOnClickListener { openFieldImage(field) }
            }
            card.addView(photo, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) })
            lifecycleScope.launch {
                val bytes = imageDao.get(field.id) ?: return@launch
                val bitmap = withContext(Dispatchers.Default) { FieldImageCodec.decodeStored(bytes, true) }
                if (card.parent != null) photo.setImageBitmap(bitmap)
                else bitmap?.recycle()
            }
        }

        card.setOnClickListener {

    val intent =
        Intent(
            this,
            FieldDetailsActivity::class.java
        )

    intent.putExtra(
        FieldDetailsActivity.EXTRA_FIELD_ID,
        field.id
    )

    startActivity(intent)
}

        card.setOnLongClickListener {
            showArchiveDialog(field)
            true
        }

        fieldsContainer.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {

                bottomMargin =
                    (12 * density).toInt()
            }
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun fieldAction(resource: Int, label: String, action: () -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(resource)
            contentDescription = label
            val style = android.util.TypedValue()
            if (theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, style, true))
                setBackgroundResource(style.resourceId)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnClickListener { action() }
        }

    private fun showFieldMenu(anchor: View, field: FieldEntity, hasImage: Boolean) {
        PopupMenu(this, anchor).apply {
            if (hasImage) {
                menu.add(0, 1, 0, "Заменить изображение")
                menu.add(0, 2, 1, "Удалить изображение")
            }
            val delete = android.text.SpannableString("Удалить поле").apply {
                setSpan(android.text.style.ForegroundColorSpan(Color.rgb(183, 28, 28)), 0, length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            menu.add(0, 3, 2, delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> pickImage(field)
                    2 -> AlertDialog.Builder(this@FieldsActivity)
                        .setTitle("Удалить изображение?")
                        .setMessage("Запись о поле сохранится.")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить") { _, _ ->
                            lifecycleScope.launch { imageDao.delete(field.id); loadFields() }
                        }.show()
                    3 -> showDeleteFieldDialog(field)
                }
                true
            }
            show()
        }
    }

    @Suppress("DEPRECATION")
    private fun pickImage(field: FieldEntity) {
        pendingImageFieldId = field.id
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, PICK_IMAGE)
        } catch (_: android.content.ActivityNotFoundException) {
            pendingImageFieldId = 0
            Toast.makeText(this, "Не найдено приложение для выбора изображения", Toast.LENGTH_LONG).show()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_IMAGE) return
        val fieldId = pendingImageFieldId
        pendingImageFieldId = 0
        val uri: Uri = data?.data ?: return
        if (resultCode != Activity.RESULT_OK || fieldId <= 0) return
        lifecycleScope.launch {
            try {
                val field = fieldDao.getById(fieldId) ?: return@launch
                if (!field.isActive) return@launch
                val bitmap = withContext(Dispatchers.IO) { FieldImageCodec.decodeSelection(this@FieldsActivity, uri) }
                if (!isFinishing && !isDestroyed) showImagePreview(field, bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@FieldsActivity, e.message ?: "Не удалось открыть изображение", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showImagePreview(field: FieldEntity, bitmap: Bitmap) {
        val preview = ImageView(this).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(FieldImageCodec.BACKGROUND)
            contentDescription = "Предпросмотр изображения"
        }
        val fit = RadioButton(this).apply { id = View.generateViewId(); text = "Вписать целиком" }
        val crop = RadioButton(this).apply { id = View.generateViewId(); text = "Кадрировать по центру" }
        val mode = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            addView(fit); addView(crop); check(fit.id)
            setOnCheckedChangeListener { _, selected ->
                preview.scaleType = if (selected == crop.id) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
            }
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
            val side = minOf(dp(240), (resources.displayMetrics.widthPixels - dp(80)).coerceAtLeast(dp(80)))
            addView(preview, LinearLayout.LayoutParams(side, side).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(mode)
        }
        val scroll = android.widget.ScrollView(this).apply { addView(body) }
        AlertDialog.Builder(this)
            .setTitle("Изображение поля")
            .setView(scroll)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val cropSelected = mode.checkedRadioButtonId == crop.id
                lifecycleScope.launch {
                    try {
                        val bytes = withContext(Dispatchers.Default) { FieldImageCodec.encodeSquare(bitmap, cropSelected) }
                        // Foreign key prevents attaching a photo to a deleted field.
                        val current = fieldDao.getById(field.id)
                        require(current != null && current.isActive) { "Поле больше недоступно" }
                        imageDao.save(FieldImage(field.id, bytes))
                        loadFields()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(this@FieldsActivity, e.message ?: "Не удалось сохранить изображение", Toast.LENGTH_LONG).show()
                    }
                }
            }.show()
    }

    private fun openFieldImage(field: FieldEntity) {
        lifecycleScope.launch {
            val bytes = imageDao.get(field.id) ?: return@launch
            val bitmap = withContext(Dispatchers.Default) { FieldImageCodec.decodeStored(bytes, false) } ?: return@launch
            if (isFinishing || isDestroyed) { bitmap.recycle(); return@launch }
            val dialog = Dialog(this@FieldsActivity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
            val photo = ImageView(this@FieldsActivity).apply {
                setImageBitmap(bitmap)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
                contentDescription = "Изображение поля ${field.name}. Нажмите для закрытия."
                setOnClickListener { dialog.dismiss() }
            }
            dialog.setContentView(photo)
            dialog.show()
            dialog.window?.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
            dialog.setOnDismissListener { photo.setImageDrawable(null); bitmap.recycle() }
        }
    }

    private class SquareFieldImageView(context: android.content.Context) : AppCompatImageView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val side = MeasureSpec.getSize(widthMeasureSpec)
            val exact = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY)
            super.onMeasure(exact, exact)
        }
    }

    private fun showFieldDialog(
        existingField: FieldEntity? = null
    ) {

        val density =
            resources.displayMetrics.density

        val container =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                setPadding(
                    (20 * density).toInt(),
                    0,
                    (20 * density).toInt(),
                    0
                )
            }

        val editName =
            EditText(this).apply {

                hint = "Название поля"

                setText(
                    existingField?.name
                        .orEmpty()
                )
            }

        val editArea =
            EditText(this).apply {

                hint = "Площадь, га"

                inputType =
                    InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL

                setText(
                    existingField
                        ?.areaHa
                        ?.let {
                            formatArea(it)
                        }
                        .orEmpty()
                )
            }

        val editLocation =
            EditText(this).apply {

                hint =
                    "Местоположение / описание"

                setText(
                    existingField
                        ?.location
                        .orEmpty()
                )
            }

        val editNote =
            EditText(this).apply {

                hint = "Примечание"

                minLines = 2

                gravity =
                    Gravity.TOP

                setText(
                    existingField
                        ?.note
                        .orEmpty()
                )
            }

        container.addView(editName)
        container.addView(editArea)
        container.addView(editLocation)
        container.addView(editNote)

        val dialog =
            AlertDialog.Builder(this)
                .setTitle(
                    if (
                        existingField == null
                    ) {
                        "Новое поле"
                    } else {
                        "Редактирование поля"
                    }
                )
                .setView(container)
                .setNegativeButton(
                    "Отмена",
                    null
                )
                .setPositiveButton(
                    "Сохранить",
                    null
                )
                .create()

        dialog.setOnShowListener {

            dialog
                .getButton(
                    AlertDialog.BUTTON_POSITIVE
                )
                .setOnClickListener {

                    val name =
                        editName
                            .text
                            .toString()
                            .trim()

                    if (name.isBlank()) {

                        editName.error =
                            "Введите название поля"

                        return@setOnClickListener
                    }

                    val areaText =
                        editArea
                            .text
                            .toString()
                            .trim()
                            .replace(
                                ',',
                                '.'
                            )

                    val area =
                        if (
                            areaText.isBlank()
                        ) {
                            null
                        } else {
                            areaText.toDoubleOrNull()
                        }

                    if (
                        areaText.isNotBlank() &&
                        area == null
                    ) {

                        editArea.error =
                            "Проверьте площадь"

                        return@setOnClickListener
                    }

                    if (
                        area != null &&
                        area <= 0.0
                    ) {

                        editArea.error =
                            "Площадь должна быть больше нуля"

                        return@setOnClickListener
                    }

                    val location =
                        editLocation
                            .text
                            .toString()
                            .trim()
                            .ifBlank {
                                null
                            }

                    val note =
                        editNote
                            .text
                            .toString()
                            .trim()
                            .ifBlank {
                                null
                            }

                    lifecycleScope.launch {

                        if (
                            existingField == null
                        ) {

                            fieldDao.insert(
                                FieldEntity(
                                    name = name,
                                    areaHa = area,
                                    location = location,
                                    note = note
                                )
                            )

                        } else {

                            fieldDao.update(
                                existingField.copy(
                                    name = name,
                                    areaHa = area,
                                    location = location,
                                    note = note
                                )
                            )
                        }

                        dialog.dismiss()

                        loadFields()
                    }
                }
        }

        dialog.show()
    }

    private fun showDeleteFieldDialog(
        field: FieldEntity
    ) {

        AlertDialog.Builder(this)
            .setTitle(
                "Удалить поле?"
            )
            .setMessage(
                "Поле «${field.name}» будет удалено из базы. " +
                    "Удаление возможно только если с ним не осталось " +
                    "связанных сезонных записей."
            )
            .setNegativeButton(
                "Отмена",
                null
            )
            .setPositiveButton(
                "Удалить"
            ) { _, _ ->

                lifecycleScope.launch {

                    val linkedWorks =
                        fieldDao.countLinkedSeasonWorks(
                            field.id
                        )

                    val linkedEvents =
                        fieldDao.countLinkedFarmEvents(
                            field.id
                        )

                    if (
                        linkedWorks > 0 ||
                        linkedEvents > 0
                    ) {

                        AlertDialog.Builder(
                            this@FieldsActivity
                        )
                            .setTitle(
                                "Поле используется"
                            )
                            .setMessage(
                                "Нельзя удалить поле «${field.name}». " +
                                    "Связанных сезонных записей: " +
                                    linkedWorks +
                                    ", событий общего журнала: " +
                                    linkedEvents +
                                    ". Сначала удалите связанные записи."
                            )
                            .setPositiveButton(
                                "ОК",
                                null
                            )
                            .show()

                        return@launch
                    }

                    try {

                        fieldDao.deleteById(
                            field.id
                        )

                        Toast.makeText(
                            this@FieldsActivity,
                            "Поле удалено",
                            Toast.LENGTH_SHORT
                        ).show()

                        loadFields()

                    } catch (
                        error: Exception
                    ) {

                        AlertDialog.Builder(
                            this@FieldsActivity
                        )
                            .setTitle(
                                "Не удалось удалить поле"
                            )
                            .setMessage(
                                error.message
                                    ?: "Поле связано с другими данными."
                            )
                            .setPositiveButton(
                                "ОК",
                                null
                            )
                            .show()
                    }
                }
            }
            .show()
    }

    private fun showArchiveDialog(
        field: FieldEntity
    ) {

        AlertDialog.Builder(this)
            .setTitle(
                "Убрать поле из списка?"
            )
            .setMessage(
                "Поле «${field.name}» будет перенесено в архив. " +
                "Его ID и связь с будущими рабочими записями сохранятся."
            )
            .setNegativeButton(
                "Отмена",
                null
            )
            .setPositiveButton(
                "В архив"
            ) { _, _ ->

                lifecycleScope.launch {

                    fieldDao.archive(
                        field.id
                    )

                    Toast.makeText(
                        this@FieldsActivity,
                        "Поле перенесено в архив",
                        Toast.LENGTH_SHORT
                    ).show()

                    loadFields()
                }
            }
            .show()
    }

    private fun formatArea(
        area: Double
    ): String {

        return if (
            area % 1.0 == 0.0
        ) {
            area.toInt().toString()
        } else {
            area
                .toString()
                .replace(
                    '.',
                    ','
                )
        }
    }
}
