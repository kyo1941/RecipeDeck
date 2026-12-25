package com.example.recipedeck.domain.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.StoredAggregateRestoration
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.amount.multiplierOrFail
import com.example.recipedeck.domain.amount.quantityOrFail
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.notBlankStringOrFail
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(StoredAggregateRestoration::class)
class ShoppingSessionTest {
    private val createdAt = Instant.parse("2026-10-04T10:00:00Z")
    private val mapoTofu = RecipeId("mapo-tofu")
    private val friedRice = RecipeId("fried-rice")
    private val greenOnionId = ItemId("green-onion")
    private val greenOnion = notBlankStringOrFail("長ネギ")
    private val doubanjiang = notBlankStringOrFail("豆板醤")
    private val onePiece = Amount(quantityOrFail(1), QuantityNotation.FRACTION, AmountUnit.PIECE)
    private val greenOnionItem = SessionItem(SessionItemId("green-onion-item"), greenOnion, greenOnionId, manualAddition = null)

    private fun ingredient(
        displayName: NotBlankString,
        itemId: ItemId? = null,
        amount: Amount? = onePiece,
        isExcluded: Boolean = false,
    ) = AddedRecipeIngredient(displayName, itemId, amount, isExcluded)

    private fun sessionWithMapoTofu(vararg ingredients: AddedRecipeIngredient) =
        assertNotNull(ShoppingSession.createWithRecipes(createdAt, listOf(AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(2), ingredients.toList())))).session

    private fun ShoppingSession.withAddedMapoTofu(vararg ingredients: AddedRecipeIngredient) =
        withAddedRecipes(listOf(AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(2), ingredients.toList()))).session

    private fun sourceOf(id: String, item: SessionItem) = SessionRecipeIngredient(ShoppingListItemSourceId(id), item.id, onePiece, isExcluded = false)

    private fun mapoTofuRecipe(vararg ingredients: SessionRecipeIngredient) =
        SessionRecipe(SessionRecipeId("mapo-tofu-recipe"), mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(2), ingredients.toList().toImmutableList())

    private fun restore(recipes: List<SessionRecipe>, items: List<SessionItem>) =
        ShoppingSession.of(ShoppingSessionId("session"), createdAt, recipes.toImmutableList(), items.toImmutableList())

    private fun sessionOrFail(recipes: List<SessionRecipe>, items: List<SessionItem>) =
        assertNotNull(restore(recipes, items))

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeからはじめて作ると元のRecipeと名前と倍率と材料を写したSession内のRecipeができる() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))

        val recipe = session.recipes.single()
        val item = session.items.single()
        assertEquals(createdAt, session.createdAt)
        assertEquals(mapoTofu, recipe.sourceRecipeId)
        assertEquals("麻婆豆腐", recipe.recipeName.value)
        assertEquals(multiplierOrFail(2), recipe.multiplier)
        assertEquals(greenOnion, item.displayName)
        assertEquals(greenOnionId, item.itemId)
        assertNull(item.manualAddition)
        val recipeIngredient = recipe.ingredients.single()
        assertEquals(item.id, recipeIngredient.sessionItemId)
        assertEquals(onePiece, recipeIngredient.amount)
        assertFalse(recipeIngredient.isExcluded)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeを足すと足したSession内のRecipeのIDを返す() {
        val first = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))

        val (session, sessionRecipeIds) = first.withAddedRecipes(listOf(AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId)))))

        assertEquals(session.recipes.single { it.sourceRecipeId == friedRice }.id, sessionRecipeIds.single())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 複数のRecipeをまとめて足すと足した順にSession内のRecipeとIDができる() {
        val (session, sessionRecipeIds) = assertNotNull(
            ShoppingSession.createWithRecipes(
                createdAt,
                listOf(
                    AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(2), listOf(ingredient(greenOnion, greenOnionId))),
                    AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId))),
                ),
            ),
        )

        assertEquals(listOf(mapoTofu, friedRice), session.recipes.map { it.sourceRecipeId })
        assertEquals(session.recipes.map { it.id }, sessionRecipeIds)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 複数のRecipeをまとめて足しても同じ品目は1つにまとめる() {
        val session = assertNotNull(
            ShoppingSession.createWithRecipes(
                createdAt,
                listOf(
                    AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(2), listOf(ingredient(greenOnion, greenOnionId))),
                    AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId))),
                ),
            ),
        ).session

        assertEquals(greenOnion, session.items.single().displayName)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 足すRecipeがなければSessionを作れない() {
        assertNull(ShoppingSession.createWithRecipes(createdAt, emptyList()))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ品目の材料でもSession内の材料はそれぞれ別の内訳のIDを持つ() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(greenOnion, greenOnionId))
            .withAddedMapoTofu(ingredient(greenOnion, greenOnionId))

        val ids = session.recipes.flatMap { recipe -> recipe.ingredients.map { it.id } }
        assertEquals(3, ids.toSet().size)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じItemの材料が複数あってもSessionItemは1つにまとめる() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(greenOnion, greenOnionId, amount = null))

        val item = session.items.single()
        assertEquals(listOf(item.id, item.id), session.recipes.single().ingredients.map { it.sessionItemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ表示名のSession限定の品目はSessionItemを1つにまとめる() {
        val session = sessionWithMapoTofu(ingredient(doubanjiang), ingredient(doubanjiang))

        val item = session.items.single()
        assertEquals(doubanjiang, item.displayName)
        assertNull(item.itemId)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じItemでも表示名が違えば別のSessionItemにする() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))
            .withAddedMapoTofu(ingredient(notBlankStringOrFail("白ネギ"), greenOnionId))

        assertEquals(listOf("長ネギ", "白ネギ"), session.items.map { it.displayName.value })
        assertEquals(listOf(greenOnionId, greenOnionId), session.items.map { it.itemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ表示名でもItemとSession限定の品目は別のSessionItemにする() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(greenOnion))

        assertEquals(listOf(greenOnionId, null), session.items.map { it.itemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを2回足すと別々のSession内のRecipeになる() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId)).withAddedMapoTofu(ingredient(greenOnion, greenOnionId))

        assertEquals(2, session.recipes.size)
        assertNotEquals(session.recipes[0].id, session.recipes[1].id)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを2回足しても同じ品目のSessionItemを使い回す() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId)).withAddedMapoTofu(ingredient(greenOnion, greenOnionId))

        val item = session.items.single()
        assertEquals(listOf(item.id, item.id), session.recipes.map { it.ingredients.single().sessionItemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外した材料もSessionItemを指す行として残す() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId, isExcluded = true))

        val recipeIngredient = session.recipes.single().ingredients.single()
        assertEquals(session.items.single().id, recipeIngredient.sessionItemId)
        assertTrue(recipeIngredient.isExcluded)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料のないRecipeだけでもSessionになり品目は空になる() {
        val session = sessionWithMapoTofu()

        assertEquals(1, session.recipes.size)
        assertEquals(emptyList(), session.items)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストはSessionItemごとに項目を作り全てのSession内のRecipeからその品目の材料を内訳として集める() {
        val halfPiece = Amount(quantityOrFail(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE)
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang, amount = null))
            .withAddedRecipes(listOf(AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId, amount = halfPiece))))).session

        val (mapoTofuGreenOnion, mapoTofuDoubanjiang) = session.recipes[0].ingredients.map { it.id }
        val (mapoTofuRecipeId, friedRiceRecipeId) = session.recipes.map { it.id }
        val friedRiceGreenOnion = session.recipes[1].ingredients.single().id

        val shoppingList = session.toShoppingList(purchasedSourceIds = emptySet())

        assertEquals(session.items.map { it.id }, shoppingList.map { it.sessionItemId })
        assertEquals(listOf("長ネギ", "豆板醤"), shoppingList.map { it.displayName.value })
        assertEquals(listOf(greenOnionId, null), shoppingList.map { it.itemId })
        assertEquals(
            listOf<ShoppingListItemSource>(
                ShoppingListItemSource.FromRecipe(mapoTofuGreenOnion, mapoTofuRecipeId, mapoTofu, notBlankStringOrFail("麻婆豆腐"), onePiece, isExcluded = false, isPurchased = false),
                ShoppingListItemSource.FromRecipe(friedRiceGreenOnion, friedRiceRecipeId, friedRice, notBlankStringOrFail("炒飯"), halfPiece, isExcluded = false, isPurchased = false),
            ),
            shoppingList[0].sources,
        )
        assertEquals(
            listOf<ShoppingListItemSource>(ShoppingListItemSource.FromRecipe(mapoTofuDoubanjiang, mapoTofuRecipeId, mapoTofu, notBlankStringOrFail("麻婆豆腐"), amount = null, isExcluded = false, isPurchased = false)),
            shoppingList[1].sources,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料が全て除外された品目も除外した内訳を持つ項目として買い物リストに残す() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId, isExcluded = true))

        val mapoTofuRecipeId = session.recipes.single().id
        val excludedGreenOnion = session.recipes.single().ingredients.single().id

        val sources = session.toShoppingList(purchasedSourceIds = emptySet()).single().sources

        assertEquals(
            listOf<ShoppingListItemSource>(ShoppingListItemSource.FromRecipe(excludedGreenOnion, mapoTofuRecipeId, mapoTofu, notBlankStringOrFail("麻婆豆腐"), onePiece, isExcluded = true, isPurchased = false)),
            sources,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストの内訳は購入済みの内訳のIDに含まれるものだけが購入済みになる() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang))
        val (purchasedGreenOnion, _) = session.recipes.single().ingredients.map { it.id }

        val shoppingList = session.toShoppingList(purchasedSourceIds = setOf(purchasedGreenOnion))

        assertEquals(listOf(true, false), shoppingList.map { it.sources.single().isPurchased })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 手動追加は品目の内訳の最後に並ぶ() {
        val manualAddition = ManualAddition(ShoppingListItemSourceId("manual-green-onion"), onePiece)
        val session = sessionOrFail(
            recipes = listOf(mapoTofuRecipe(SessionRecipeIngredient(ShoppingListItemSourceId("mapo-tofu-green-onion"), greenOnionItem.id, amount = null, isExcluded = false))),
            items = listOf(greenOnionItem.copy(manualAddition = manualAddition)),
        )

        val sources = session.toShoppingList(purchasedSourceIds = setOf(manualAddition.id)).single().sources

        assertEquals(
            listOf(
                ShoppingListItemSource.FromRecipe(ShoppingListItemSourceId("mapo-tofu-green-onion"), SessionRecipeId("mapo-tofu-recipe"), mapoTofu, notBlankStringOrFail("麻婆豆腐"), amount = null, isExcluded = false, isPurchased = false),
                ShoppingListItemSource.Manual(manualAddition.id, onePiece, isPurchased = true),
            ),
            sources,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 手動追加だけの品目も買い物項目になる() {
        val manualAddition = ManualAddition(ShoppingListItemSourceId("manual-green-onion"), amount = null)
        val session = sessionOrFail(recipes = emptyList(), items = listOf(greenOnionItem.copy(manualAddition = manualAddition)))

        val item = session.toShoppingList(purchasedSourceIds = emptySet()).single()

        assertEquals(greenOnionItem.id, item.sessionItemId)
        assertEquals(listOf<ShoppingListItemSource>(ShoppingListItemSource.Manual(manualAddition.id, amount = null, isPurchased = false)), item.sources)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 操作で作ったSessionの中身を渡すと同じSessionに戻る() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang, isExcluded = true))

        assertEquals(session, ShoppingSession.of(session.id, session.createdAt, session.recipes, session.items))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeも手動追加もなければ戻せない() {
        assertNull(restore(recipes = emptyList(), items = emptyList()))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Itemへのつながりと表示名がどちらも同じ品目が2つあると戻せない() {
        val sameGreenOnionItem = greenOnionItem.copy(id = SessionItemId("another-green-onion"))

        assertNull(
            restore(
                recipes = listOf(mapoTofuRecipe(sourceOf("first", greenOnionItem), sourceOf("second", sameGreenOnionItem))),
                items = listOf(greenOnionItem, sameGreenOnionItem),
            ),
        )
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 品目のIDが重複していると戻せない() {
        val doubanjiangItem = SessionItem(greenOnionItem.id, doubanjiang, itemId = null, manualAddition = null)

        assertNull(restore(recipes = listOf(mapoTofuRecipe(sourceOf("green-onion", greenOnionItem))), items = listOf(greenOnionItem, doubanjiangItem)))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Session内のRecipeのIDが重複していると戻せない() {
        val first = mapoTofuRecipe(sourceOf("first", greenOnionItem))
        val second = first.copy(ingredients = persistentListOf(sourceOf("second", greenOnionItem)))

        assertNull(restore(recipes = listOf(first, second), items = listOf(greenOnionItem)))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 材料と手動追加で内訳のIDが重複していると戻せない() {
        val duplicatedId = ShoppingListItemSourceId("duplicated")
        val recipe = mapoTofuRecipe(SessionRecipeIngredient(duplicatedId, greenOnionItem.id, onePiece, isExcluded = false))

        assertNull(restore(recipes = listOf(recipe), items = listOf(greenOnionItem.copy(manualAddition = ManualAddition(duplicatedId, onePiece)))))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 材料が指す品目がSessionにないと戻せない() {
        assertNull(restore(recipes = listOf(mapoTofuRecipe(sourceOf("green-onion", greenOnionItem))), items = emptyList()))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 材料からも手動追加からも指されない品目があると戻せない() {
        assertNull(restore(recipes = emptyList(), items = listOf(greenOnionItem)))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeを外すと外したRecipeと参照されなくなった品目だけを除き外した内訳のIDを返す() {
        val first = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))
        val addedSecond = first.withAddedRecipes(
            listOf(
                AddedRecipe(
                    friedRice,
                    notBlankStringOrFail("炒飯"),
                    multiplierOrFail(1),
                    listOf(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang)),
                ),
            ),
        )
        val removedIds = addedSecond.session.recipes[1].ingredients.map { it.id }.toSet()

        val result = addedSecond.session.withoutRecipes(setOf(addedSecond.sessionRecipeIds.single()))

        assertEquals(ShoppingSession.RecipesRemoved.Remaining(first, removedIds), result)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外した材料から指されている品目はほかのRecipeを外しても残す() {
        val first = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId, isExcluded = true))
        val addedSecond = first.withAddedRecipes(listOf(AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId)))))
        val removedIds = addedSecond.session.recipes[1].ingredients.map { it.id }.toSet()

        val result = addedSecond.session.withoutRecipes(setOf(addedSecond.sessionRecipeIds.single()))

        assertEquals(ShoppingSession.RecipesRemoved.Remaining(first, removedIds), result)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 手動追加のある品目は全てのRecipeを外しても残す() {
        val manualAddition = ManualAddition(ShoppingListItemSourceId("manual-green-onion"), onePiece)
        val manualItem = greenOnionItem.copy(manualAddition = manualAddition)
        val recipeSource = sourceOf("recipe-green-onion", manualItem)
        val recipe = mapoTofuRecipe(recipeSource)
        val session = sessionOrFail(recipes = listOf(recipe), items = listOf(manualItem))

        val result = session.withoutRecipes(setOf(recipe.id))

        assertEquals(
            ShoppingSession.RecipesRemoved.Remaining(
                session = sessionOrFail(recipes = emptyList(), items = listOf(manualItem)),
                removedSourceIds = setOf(recipeSource.id),
            ),
            result,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 全てのRecipeを外して品目も残らなければ空になったことを返す() {
        val addedFirst = assertNotNull(ShoppingSession.createWithRecipes(createdAt, listOf(AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId))))))
        val addedSecond = addedFirst.session.withAddedRecipes(listOf(AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(doubanjiang)))))

        val result = addedSecond.session.withoutRecipes(setOf(addedFirst.sessionRecipeIds.single(), addedSecond.sessionRecipeIds.single()))

        assertEquals(ShoppingSession.RecipesRemoved.BecameEmpty, result)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料のないRecipeだけを外すと空になったことを返す() {
        val added = assertNotNull(ShoppingSession.createWithRecipes(createdAt, listOf(AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(1), emptyList()))))

        val result = added.session.withoutRecipes(setOf(added.sessionRecipeIds.single()))

        assertEquals(ShoppingSession.RecipesRemoved.BecameEmpty, result)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料のない別のRecipeが残っていれば空にならない() {
        val first = sessionWithMapoTofu()
        val addedSecond = first.withAddedRecipes(listOf(AddedRecipe(friedRice, notBlankStringOrFail("炒飯"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId)))))
        val removedIds = addedSecond.session.recipes[1].ingredients.map { it.id }.toSet()

        val result = addedSecond.session.withoutRecipes(setOf(addedSecond.sessionRecipeIds.single()))

        assertEquals(ShoppingSession.RecipesRemoved.Remaining(first, removedIds), result)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを2回足したうち片方だけを外すと残りの1件は残る() {
        val first = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))
        val second = first.withAddedRecipes(listOf(AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(2), listOf(ingredient(greenOnion, greenOnionId)))))
        val removedIds = second.session.recipes[1].ingredients.map { it.id }.toSet()

        val result = second.session.withoutRecipes(setOf(second.sessionRecipeIds.single()))

        assertEquals(ShoppingSession.RecipesRemoved.Remaining(first, removedIds), result)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 指定したRecipeのIDが1つでもSessionになければNotFoundを返す() {
        val added = assertNotNull(ShoppingSession.createWithRecipes(createdAt, listOf(AddedRecipe(mapoTofu, notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(1), listOf(ingredient(greenOnion, greenOnionId))))))

        assertEquals(
            ShoppingSession.RecipesRemoved.NotFound,
            added.session.withoutRecipes(setOf(added.sessionRecipeIds.single(), SessionRecipeId("missing"))),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 内訳を今回は不要にすると指定した内訳だけが除外されほかの内訳と品目は変わらない() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang))
            .withAddedMapoTofu(ingredient(greenOnion, greenOnionId))
        val firstGreenOnion = session.recipes.first().ingredients.first().id

        val marked = assertNotNull(session.withRecipeSourcesMarkedExcluded(setOf(firstGreenOnion), isExcluded = true))

        assertEquals(setOf(firstGreenOnion), marked.changedSourceIds)
        assertEquals(listOf(true, false, false), marked.session.recipes.flatMap { it.ingredients }.map { it.isExcluded })
        assertEquals(session.items, marked.session.items)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun すでに今回は不要の内訳は変えた内訳に含めない() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId, isExcluded = true), ingredient(doubanjiang))
        val (alreadyExcluded, doubanjiangSource) = session.recipes.single().ingredients.map { it.id }

        val marked = assertNotNull(session.withRecipeSourcesMarkedExcluded(setOf(alreadyExcluded, doubanjiangSource), isExcluded = true))

        assertEquals(setOf(doubanjiangSource), marked.changedSourceIds)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回は不要にした内訳を戻すと元のSessionになる() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang))
        val greenOnionSource = session.recipes.single().ingredients.first().id
        val marked = assertNotNull(session.withRecipeSourcesMarkedExcluded(setOf(greenOnionSource), isExcluded = true))

        val restored = marked.session.withRecipeSourcesMarkedExcluded(setOf(greenOnionSource), isExcluded = false)

        assertEquals(session, restored?.session)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun すべての内訳を今回は不要にしてもSessionにRecipeと品目が残る() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))

        val marked = assertNotNull(session.withRecipeSourcesMarkedExcluded(setOf(session.recipes.single().ingredients.single().id), isExcluded = true))

        assertEquals(session.recipes.map { it.id }, marked.session.recipes.map { it.id })
        assertEquals(session.items, marked.session.items)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 指定した内訳が1つでもSession内の材料になければ今回は不要にできない() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId))
        val greenOnionSource = session.recipes.single().ingredients.single().id

        assertNull(session.withRecipeSourcesMarkedExcluded(setOf(greenOnionSource, ShoppingListItemSourceId("not-in-session")), isExcluded = true))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Itemへのつながりを付け替えてもつながり以外は変わらない() {
        val session = sessionWithMapoTofu(ingredient(greenOnion, greenOnionId), ingredient(doubanjiang))
        val leekId = ItemId("leek")

        val replaced = session.withItemLinkReplaced(itemIdToRemove = greenOnionId, itemIdToKeep = leekId)

        assertEquals(listOf(session.items[0].copy(itemId = leekId), session.items[1]), replaced.items)
        assertEquals(session.recipes, replaced.recipes)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 付け替えると同じ品目が2つになるならその品目のつながりは変えない() {
        val leekId = ItemId("leek")
        val session = sessionWithMapoTofu(
            ingredient(greenOnion, greenOnionId),
            ingredient(greenOnion, leekId),
            ingredient(doubanjiang, greenOnionId),
        )

        val replaced = session.withItemLinkReplaced(itemIdToRemove = greenOnionId, itemIdToKeep = leekId)

        assertEquals(listOf(greenOnionId, leekId, leekId), replaced.items.map { it.itemId })
        assertNotNull(restore(replaced.recipes, replaced.items))
    }
}
