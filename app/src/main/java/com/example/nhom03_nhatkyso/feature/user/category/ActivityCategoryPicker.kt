package com.example.nhom03_nhatkyso.feature.user.category

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.databinding.ViewCategoryChoiceBinding
import com.example.nhom03_nhatkyso.domain.model.ActivityCategory
import com.google.android.material.textfield.MaterialAutoCompleteTextView

/** Giữ ID riêng; chuỗi hiển thị có emoji không được lưu vào tên danh mục. */
class ActivityCategoryPicker(private val input: MaterialAutoCompleteTextView,
                             private val onSelected: (String) -> Unit) {
    private var values = emptyList<ActivityCategory>()
    var selectedId: String? = null
        private set
    val selected: ActivityCategory? get() = values.firstOrNull { it.id == selectedId }

    init {
        input.keyListener = null
        input.setOnClickListener { input.showDropDown() }
        input.setOnItemClickListener { _, _, position, _ ->
            values.getOrNull(position)?.let { select(it); onSelected(it.id) }
        }
    }
    fun submit(categories: List<ActivityCategory>, wantedId: String?) {
        values = categories
        input.setAdapter(ChoiceAdapter(input.context, categories))
        val choice = categories.firstOrNull { it.id == wantedId }
            ?: if (wantedId == null) categories.firstOrNull() else categories.firstOrNull { it.isOther }
        if (choice == null) { selectedId = null; input.setText("", false) }
        else { select(choice); onSelected(choice.id) }
    }
    private fun select(category: ActivityCategory) {
        selectedId = category.id
        input.setText("${CategoryPalette.emoji(category.iconKey)}  ${category.name}", false)
    }
    private class ChoiceAdapter(context: Context, private val choices: List<ActivityCategory>) :
        ArrayAdapter<ActivityCategory>(context, R.layout.view_category_choice, choices) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val ui = if (convertView == null) ViewCategoryChoiceBinding.inflate(LayoutInflater.from(context), parent, false)
            else ViewCategoryChoiceBinding.bind(convertView)
            val item = choices[position]
            CategoryPalette.badge(ui.tvIcon, item)
            ui.tvName.text = item.name
            return ui.root
        }
        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) = getView(position, convertView, parent)
    }
}