package com.personal.tubeauto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template

/** หน้าค้นหาด้วยคีย์บอร์ดของ Android Auto (ใช้ได้ตอนจอดเท่านั้น ระบบรถจะบล็อกเองตอนวิ่ง) */
class SearchScreen(
    carContext: CarContext,
    private val onQuery: (String) -> Unit
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val callback = object : SearchTemplate.SearchCallback {
            override fun onSearchSubmitted(searchText: String) {
                val q = searchText.trim()
                if (q.isNotEmpty()) onQuery(q)
                screenManager.pop()
            }
        }
        return SearchTemplate.Builder(callback)
            .setHeaderAction(Action.BACK)
            .setSearchHint("ค้นหาวิดีโอ YouTube")
            .setShowKeyboardByDefault(true)
            .setItemList(
                ItemList.Builder()
                    .setNoItemsMessage("พิมพ์คำค้นแล้วกดค้นหา")
                    .build()
            )
            .build()
    }
}
