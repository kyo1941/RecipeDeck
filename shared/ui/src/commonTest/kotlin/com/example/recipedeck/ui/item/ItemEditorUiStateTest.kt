package com.example.recipedeck.ui.item

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ItemEditorUiStateTest {
    private val onion = item("item-onion", "玉ねぎ")
    private val editor = ItemEditorUiState.startingWith("玉ねき")

    @Test
    @TestCase(Situation.NORMAL)
    fun 登録済みのItemは確かめた表示名のままの間だけ示す() {
        val registered = editor.withDisplayNameChanged("玉ねぎ").alreadyRegistered(onion)

        assertEquals(onion, registered.registeredItem)
        assertNull(registered.withDisplayNameChanged("玉ねぎ2").registeredItem)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 登録済みのItemが見つかっても保存の失敗の表示を残す() {
        val found = editor.saveFailed().registeredItemFound(RegisteredItemMatch(editor.displayName, onion))

        assertEquals(onion, found.registeredItem)
        assertEquals(ItemEditorPhase.SaveFailed, found.phase)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 打ち直すと名前が要ることと保存の失敗の表示を消す() {
        assertEquals(ItemEditorPhase.Editing, editor.displayNameRequired().withDisplayNameChanged("玉").phase)
        assertEquals(ItemEditorPhase.Editing, editor.saveFailed().withDisplayNameChanged("玉").phase)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 保存中は表示名を変えず重ねて保存せず閉じない() {
        val saving = assertNotNull(editor.withDisplayNameChanged("玉ねぎ").saveRequested())

        assertEquals(saving, saving.withDisplayNameChanged("豆腐"))
        assertNull(saving.saveRequested())
        assertEquals(ItemEditorStatus.InProgress(saving), saving.closeRequested())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 変更がなければ確かめずに閉じる() {
        assertEquals(ItemEditorStatus.Finished, editor.closeRequested())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 変更があれば閉じる前に破棄するかを確かめる() {
        val changed = editor.withDisplayNameChanged("玉ねぎ")

        assertEquals(ItemEditorStatus.InProgress(changed.copy(phase = ItemEditorPhase.ConfirmingDiscard)), changed.closeRequested())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 破棄をやめると変更した入力に戻る() {
        val changed = editor.withDisplayNameChanged("玉ねぎ")

        assertEquals(changed, changed.copy(phase = ItemEditorPhase.ConfirmingDiscard).discardCanceled())
    }
}
