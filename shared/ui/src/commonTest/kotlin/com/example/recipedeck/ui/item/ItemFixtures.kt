package com.example.recipedeck.ui.item

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import kotlin.test.fail

fun item(id: String, displayName: String) = Item(ItemId(id), NotBlankString.of(displayName) ?: fail("表示名が空白になっている"))
