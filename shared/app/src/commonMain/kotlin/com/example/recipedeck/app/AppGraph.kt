package com.example.recipedeck.app

import androidx.room3.RoomDatabase
import com.example.recipedeck.data.RecipeDeckDatabase
import com.example.recipedeck.data.RoomTransactionRunner
import com.example.recipedeck.data.buildRecipeDeckDatabase
import com.example.recipedeck.data.item.RoomItemRepository
import com.example.recipedeck.data.recipe.RoomRecipeRepository
import com.example.recipedeck.data.shopping.RoomPurchaseRecordRepository
import com.example.recipedeck.data.shopping.RoomShoppingSessionRepository
import com.example.recipedeck.domain.TransactionRunner
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.shopping.PurchaseRecordRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.ui.ScreenViewModels
import com.example.recipedeck.ui.item.CreateItemViewModel
import com.example.recipedeck.ui.item.ItemListViewModel
import com.example.recipedeck.ui.item.RegisteredItemFinder
import com.example.recipedeck.ui.item.RenameItemViewModel
import com.example.recipedeck.ui.item.RenameItemViewModelFactory
import com.example.recipedeck.ui.recipe.CreateRecipeViewModel
import com.example.recipedeck.ui.recipe.CreateRecipeViewModelFactory
import com.example.recipedeck.ui.recipe.EditRecipeViewModel
import com.example.recipedeck.ui.recipe.EditRecipeViewModelFactory
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
import com.example.recipedeck.ui.recipe.LeftoverRecipeEditKeeper
import com.example.recipedeck.ui.recipe.LeftoverRecipeEditKey
import com.example.recipedeck.ui.recipe.LeftoverRecipeEditStore
import com.example.recipedeck.ui.recipe.RecipeListViewModel
import com.example.recipedeck.ui.recipe.RecipeViewModel
import com.example.recipedeck.ui.recipe.RecipeViewModelFactory
import com.example.recipedeck.ui.settings.AppVersion
import com.example.recipedeck.ui.settings.AppearanceStore
import com.example.recipedeck.ui.settings.AppearanceViewModel
import com.example.recipedeck.ui.settings.OpenSourceLibraryCatalog
import com.example.recipedeck.ui.settings.OpenSourceLibraryListViewModel
import com.example.recipedeck.ui.settings.OpenSourceLicenseViewModel
import com.example.recipedeck.ui.settings.OpenSourceLicenseViewModelFactory
import com.example.recipedeck.ui.shopping.AddRecipeToShoppingSessionViewModel
import com.example.recipedeck.ui.shopping.AddRecipeToShoppingSessionViewModelFactory
import com.example.recipedeck.ui.shopping.AddRecipesInBulkViewModel
import com.example.recipedeck.ui.shopping.ShoppingListViewModel
import com.example.recipedeck.ui.shopping.UndoableRecipeAdditions
import com.example.recipedeck.usecase.item.CreateItemUseCase
import com.example.recipedeck.usecase.item.DuplicateCandidateFinder
import com.example.recipedeck.usecase.item.FindDuplicateCandidatesUseCase
import com.example.recipedeck.usecase.item.FindRegisteredItemUseCase
import com.example.recipedeck.usecase.item.GetItemUseCase
import com.example.recipedeck.usecase.item.MergeItemsUseCase
import com.example.recipedeck.usecase.item.ObserveItemListUseCase
import com.example.recipedeck.usecase.item.RenameItemUseCase
import com.example.recipedeck.usecase.item.SearchItemsUseCase
import com.example.recipedeck.usecase.recipe.CreateRecipeUseCase
import com.example.recipedeck.usecase.recipe.DeleteRecipeUseCase
import com.example.recipedeck.usecase.recipe.EditRecipeUseCase
import com.example.recipedeck.usecase.recipe.GetRecipeListUseCase
import com.example.recipedeck.usecase.recipe.GetRecipeUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeListUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionUseCase
import com.example.recipedeck.usecase.shopping.FindSessionDuplicateCandidatesUseCase
import com.example.recipedeck.usecase.shopping.FinishShoppingUseCase
import com.example.recipedeck.usecase.shopping.GetPlannedShoppingListUseCase
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedUseCase
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemSourcesExcludedUseCase
import com.example.recipedeck.usecase.shopping.ObserveShoppingListUseCase
import com.example.recipedeck.usecase.shopping.PlanAddingRecipesToShoppingSessionUseCase
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.time.Clock

@DependencyGraph(AppScope::class)
interface AppGraph : ScreenViewModels {
    val appVersion: AppVersion
    val findDuplicateCandidatesUseCase: FindDuplicateCandidatesUseCase
    val searchItemsUseCase: SearchItemsUseCase
    val createItemUseCase: CreateItemUseCase
    val renameItemUseCase: RenameItemUseCase
    val mergeItemsUseCase: MergeItemsUseCase
    val observeItemListUseCase: ObserveItemListUseCase
    val getItemUseCase: GetItemUseCase
    val findRegisteredItemUseCase: FindRegisteredItemUseCase
    val createRecipeUseCase: CreateRecipeUseCase
    val editRecipeUseCase: EditRecipeUseCase
    val observeRecipeListUseCase: ObserveRecipeListUseCase
    val addRecipesToShoppingSessionUseCase: AddRecipesToShoppingSessionUseCase
    val findSessionDuplicateCandidatesUseCase: FindSessionDuplicateCandidatesUseCase
    val observeShoppingListUseCase: ObserveShoppingListUseCase
    val markShoppingListItemPurchasedUseCase: MarkShoppingListItemPurchasedUseCase

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @Provides databaseBuilder: RoomDatabase.Builder<RecipeDeckDatabase>,
            @Provides leftoverRecipeEditStore: LeftoverRecipeEditStore,
            @Provides appearanceStore: AppearanceStore,
            @Provides openSourceLibraryCatalog: OpenSourceLibraryCatalog,
            @Provides appVersion: AppVersion,
        ): AppGraph
    }

    @SingleIn(AppScope::class)
    @Provides
    fun provideRecipeDeckDatabase(databaseBuilder: RoomDatabase.Builder<RecipeDeckDatabase>): RecipeDeckDatabase =
        buildRecipeDeckDatabase(databaseBuilder)

    @Provides
    fun provideTransactionRunner(database: RecipeDeckDatabase): TransactionRunner = RoomTransactionRunner(database)

    @Provides
    fun provideItemRepository(database: RecipeDeckDatabase): ItemRepository = RoomItemRepository(database)

    @Provides
    fun provideRecipeRepository(database: RecipeDeckDatabase): RecipeRepository = RoomRecipeRepository(database)

    @Provides
    fun provideShoppingSessionRepository(database: RecipeDeckDatabase): ShoppingSessionRepository =
        RoomShoppingSessionRepository(database)

    @Provides
    fun providePurchaseRecordRepository(database: RecipeDeckDatabase): PurchaseRecordRepository =
        RoomPurchaseRecordRepository(database)

    @SingleIn(AppScope::class)
    @Provides
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    fun provideClock(): Clock = Clock.System

    @SingleIn(AppScope::class)
    @Provides
    fun provideUndoableRecipeAdditions(): UndoableRecipeAdditions = UndoableRecipeAdditions()

    /**
     * TODO: AI の具象ができるまでは、候補を出さない Finder を渡している。
     *  AI の具象を作るときに、ここで機能フラグを見て、AI の具象とこれを切り替える。
     */
    @Provides
    fun provideDuplicateCandidateFinder(): DuplicateCandidateFinder = NoDuplicateCandidateFinder

    @Provides
    fun provideFindDuplicateCandidatesUseCase(
        duplicateCandidateFinder: DuplicateCandidateFinder,
    ): FindDuplicateCandidatesUseCase = FindDuplicateCandidatesUseCase(duplicateCandidateFinder)

    @Provides
    fun provideSearchItemsUseCase(itemRepository: ItemRepository): SearchItemsUseCase =
        SearchItemsUseCase(itemRepository)

    @Provides
    fun provideCreateItemUseCase(itemRepository: ItemRepository): CreateItemUseCase =
        CreateItemUseCase(itemRepository)

    @Provides
    fun provideRenameItemUseCase(itemRepository: ItemRepository): RenameItemUseCase =
        RenameItemUseCase(itemRepository)

    @Provides
    fun provideMergeItemsUseCase(
        itemRepository: ItemRepository,
        recipeRepository: RecipeRepository,
        shoppingSessionRepository: ShoppingSessionRepository,
        transactionRunner: TransactionRunner,
    ): MergeItemsUseCase = MergeItemsUseCase(itemRepository, recipeRepository, shoppingSessionRepository, transactionRunner)

    @Provides
    fun provideObserveItemListUseCase(itemRepository: ItemRepository): ObserveItemListUseCase =
        ObserveItemListUseCase(itemRepository)

    @Provides
    fun provideGetItemUseCase(itemRepository: ItemRepository): GetItemUseCase = GetItemUseCase(itemRepository)

    @Provides
    fun provideFindRegisteredItemUseCase(itemRepository: ItemRepository): FindRegisteredItemUseCase =
        FindRegisteredItemUseCase(itemRepository)

    @Provides
    fun provideCreateRecipeUseCase(
        recipeRepository: RecipeRepository,
        itemRepository: ItemRepository,
        transactionRunner: TransactionRunner,
        clock: Clock,
    ): CreateRecipeUseCase = CreateRecipeUseCase(recipeRepository, itemRepository, transactionRunner, clock)

    @Provides
    fun provideEditRecipeUseCase(
        recipeRepository: RecipeRepository,
        itemRepository: ItemRepository,
        transactionRunner: TransactionRunner,
    ): EditRecipeUseCase = EditRecipeUseCase(recipeRepository, itemRepository, transactionRunner)

    @Provides
    fun provideDeleteRecipeUseCase(recipeRepository: RecipeRepository): DeleteRecipeUseCase = DeleteRecipeUseCase(recipeRepository)

    @Provides
    fun providePlanAddingRecipesToShoppingSessionUseCase(
        recipeRepository: RecipeRepository,
        itemRepository: ItemRepository,
        shoppingSessionRepository: ShoppingSessionRepository,
        clock: Clock,
    ): PlanAddingRecipesToShoppingSessionUseCase =
        PlanAddingRecipesToShoppingSessionUseCase(recipeRepository, itemRepository, shoppingSessionRepository, clock)

    @Provides
    fun provideAddRecipesToShoppingSessionUseCase(
        planAddingRecipesToShoppingSessionUseCase: PlanAddingRecipesToShoppingSessionUseCase,
        shoppingSessionRepository: ShoppingSessionRepository,
    ): AddRecipesToShoppingSessionUseCase =
        AddRecipesToShoppingSessionUseCase(planAddingRecipesToShoppingSessionUseCase, shoppingSessionRepository)

    @Provides
    fun provideGetPlannedShoppingListUseCase(
        planAddingRecipesToShoppingSessionUseCase: PlanAddingRecipesToShoppingSessionUseCase,
        purchaseRecordRepository: PurchaseRecordRepository,
    ): GetPlannedShoppingListUseCase =
        GetPlannedShoppingListUseCase(planAddingRecipesToShoppingSessionUseCase, purchaseRecordRepository)

    @Provides
    fun provideUndoAddingRecipesToShoppingSessionUseCase(
        shoppingSessionRepository: ShoppingSessionRepository,
        purchaseRecordRepository: PurchaseRecordRepository,
        transactionRunner: TransactionRunner,
    ): UndoAddingRecipesToShoppingSessionUseCase =
        UndoAddingRecipesToShoppingSessionUseCase(shoppingSessionRepository, purchaseRecordRepository, transactionRunner)

    @Provides
    fun provideFindSessionDuplicateCandidatesUseCase(
        duplicateCandidateFinder: DuplicateCandidateFinder,
    ): FindSessionDuplicateCandidatesUseCase = FindSessionDuplicateCandidatesUseCase(duplicateCandidateFinder)

    @Provides
    fun provideObserveShoppingListUseCase(
        shoppingSessionRepository: ShoppingSessionRepository,
        purchaseRecordRepository: PurchaseRecordRepository,
    ): ObserveShoppingListUseCase = ObserveShoppingListUseCase(shoppingSessionRepository, purchaseRecordRepository)

    @Provides
    fun provideMarkShoppingListItemPurchasedUseCase(
        shoppingSessionRepository: ShoppingSessionRepository,
        purchaseRecordRepository: PurchaseRecordRepository,
    ): MarkShoppingListItemPurchasedUseCase = MarkShoppingListItemPurchasedUseCase(shoppingSessionRepository, purchaseRecordRepository)

    @Provides
    fun provideMarkShoppingListItemSourcesExcludedUseCase(
        shoppingSessionRepository: ShoppingSessionRepository,
    ): MarkShoppingListItemSourcesExcludedUseCase = MarkShoppingListItemSourcesExcludedUseCase(shoppingSessionRepository)

    @Provides
    fun provideFinishShoppingUseCase(shoppingSessionRepository: ShoppingSessionRepository): FinishShoppingUseCase =
        FinishShoppingUseCase(shoppingSessionRepository)

    @Provides
    fun provideObserveRecipeListUseCase(recipeRepository: RecipeRepository): ObserveRecipeListUseCase =
        ObserveRecipeListUseCase(recipeRepository)

    @Provides
    fun provideObserveRecipeUseCase(recipeRepository: RecipeRepository, itemRepository: ItemRepository): ObserveRecipeUseCase =
        ObserveRecipeUseCase(recipeRepository, itemRepository)

    @Provides
    fun provideGetRecipeListUseCase(recipeRepository: RecipeRepository): GetRecipeListUseCase = GetRecipeListUseCase(recipeRepository)

    @Provides
    fun provideGetRecipeUseCase(recipeRepository: RecipeRepository, itemRepository: ItemRepository): GetRecipeUseCase =
        GetRecipeUseCase(recipeRepository, itemRepository)

    @Provides
    fun provideRecipeViewModelFactory(
        observeRecipeUseCase: ObserveRecipeUseCase,
        deleteRecipeUseCase: DeleteRecipeUseCase,
        leftoverRecipeEditStore: LeftoverRecipeEditStore,
        applicationScope: CoroutineScope,
        undoAddingRecipesToShoppingSessionUseCase: UndoAddingRecipesToShoppingSessionUseCase,
        undoableRecipeAdditions: UndoableRecipeAdditions,
    ): RecipeViewModelFactory = RecipeViewModelFactory { recipeId ->
        RecipeViewModel(
            recipeId = recipeId,
            observeRecipe = observeRecipeUseCase,
            deleteRecipe = deleteRecipeUseCase,
            leftoverRecipeEditStore = leftoverRecipeEditStore,
            applicationScope = applicationScope,
            undoAddingRecipes = undoAddingRecipesToShoppingSessionUseCase,
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
    }

    @Provides
    fun provideItemCandidateSearcher(searchItemsUseCase: SearchItemsUseCase): ItemCandidateSearcher =
        ItemCandidateSearcher(searchItemsUseCase)

    @Provides
    fun provideCreateRecipeViewModelFactory(
        createRecipeUseCase: CreateRecipeUseCase,
        itemCandidateSearcher: ItemCandidateSearcher,
        leftoverRecipeEditStore: LeftoverRecipeEditStore,
    ): CreateRecipeViewModelFactory = CreateRecipeViewModelFactory { resumesLeftover ->
        CreateRecipeViewModel(
            createRecipe = createRecipeUseCase,
            itemCandidateSearcher = itemCandidateSearcher,
            leftoverEditKeeper = LeftoverRecipeEditKeeper(leftoverRecipeEditStore, LeftoverRecipeEditKey.NewRecipe),
            resumesLeftover = resumesLeftover,
        )
    }

    @Provides
    fun provideEditRecipeViewModelFactory(
        getRecipeUseCase: GetRecipeUseCase,
        editRecipeUseCase: EditRecipeUseCase,
        itemCandidateSearcher: ItemCandidateSearcher,
        leftoverRecipeEditStore: LeftoverRecipeEditStore,
    ): EditRecipeViewModelFactory = EditRecipeViewModelFactory { recipeId ->
        EditRecipeViewModel(
            recipeId = recipeId,
            getRecipe = getRecipeUseCase,
            editRecipe = editRecipeUseCase,
            itemCandidateSearcher = itemCandidateSearcher,
            leftoverEditKeeper = LeftoverRecipeEditKeeper(leftoverRecipeEditStore, LeftoverRecipeEditKey.OfRecipe(recipeId)),
        )
    }

    @Provides
    fun provideAddRecipeToShoppingSessionViewModelFactory(
        getRecipeUseCase: GetRecipeUseCase,
        addRecipesToShoppingSessionUseCase: AddRecipesToShoppingSessionUseCase,
        itemCandidateSearcher: ItemCandidateSearcher,
        undoableRecipeAdditions: UndoableRecipeAdditions,
    ): AddRecipeToShoppingSessionViewModelFactory = AddRecipeToShoppingSessionViewModelFactory { recipeId ->
        AddRecipeToShoppingSessionViewModel(
            recipeId = recipeId,
            getRecipe = getRecipeUseCase,
            addRecipesToShoppingSession = addRecipesToShoppingSessionUseCase,
            itemCandidateSearcher = itemCandidateSearcher,
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
    }

    @Provides
    fun provideRecipeListViewModel(
        observeRecipeListUseCase: ObserveRecipeListUseCase,
        leftoverRecipeEditStore: LeftoverRecipeEditStore,
    ): RecipeListViewModel = RecipeListViewModel(
        observeRecipeList = observeRecipeListUseCase,
        leftoverEdits = leftoverRecipeEditStore,
    )

    @Provides
    fun provideAppearanceViewModel(appearanceStore: AppearanceStore): AppearanceViewModel = AppearanceViewModel(appearanceStore)

    @Provides
    fun provideItemListViewModel(observeItemListUseCase: ObserveItemListUseCase): ItemListViewModel =
        ItemListViewModel(observeItemListUseCase)

    @Provides
    fun provideRegisteredItemFinder(findRegisteredItemUseCase: FindRegisteredItemUseCase): RegisteredItemFinder =
        RegisteredItemFinder(findRegisteredItemUseCase)

    @Provides
    fun provideCreateItemViewModel(
        createItemUseCase: CreateItemUseCase,
        registeredItemFinder: RegisteredItemFinder,
    ): CreateItemViewModel = CreateItemViewModel(createItemUseCase, registeredItemFinder)

    @Provides
    fun provideRenameItemViewModelFactory(
        getItemUseCase: GetItemUseCase,
        renameItemUseCase: RenameItemUseCase,
        mergeItemsUseCase: MergeItemsUseCase,
        leftoverRecipeEditStore: LeftoverRecipeEditStore,
        registeredItemFinder: RegisteredItemFinder,
    ): RenameItemViewModelFactory = RenameItemViewModelFactory { itemId ->
        RenameItemViewModel(
            itemId = itemId,
            getItem = getItemUseCase,
            renameItem = renameItemUseCase,
            mergeItems = mergeItemsUseCase,
            leftoverEdits = leftoverRecipeEditStore,
            registeredItemFinder = registeredItemFinder,
        )
    }

    @Provides
    fun provideShoppingListViewModel(
        observeShoppingListUseCase: ObserveShoppingListUseCase,
        markShoppingListItemPurchasedUseCase: MarkShoppingListItemPurchasedUseCase,
        markShoppingListItemSourcesExcludedUseCase: MarkShoppingListItemSourcesExcludedUseCase,
        undoAddingRecipesToShoppingSessionUseCase: UndoAddingRecipesToShoppingSessionUseCase,
        finishShoppingUseCase: FinishShoppingUseCase,
        undoableRecipeAdditions: UndoableRecipeAdditions,
    ): ShoppingListViewModel = ShoppingListViewModel(
        observeShoppingList = observeShoppingListUseCase,
        markShoppingListItemPurchased = markShoppingListItemPurchasedUseCase,
        markSourcesExcluded = markShoppingListItemSourcesExcludedUseCase,
        undoAddingRecipes = undoAddingRecipesToShoppingSessionUseCase,
        finishShopping = finishShoppingUseCase,
        undoableRecipeAdditions = undoableRecipeAdditions,
    )

    @Provides
    fun provideAddRecipesInBulkViewModel(
        getRecipeListUseCase: GetRecipeListUseCase,
        getRecipeUseCase: GetRecipeUseCase,
        addRecipesToShoppingSessionUseCase: AddRecipesToShoppingSessionUseCase,
        getPlannedShoppingListUseCase: GetPlannedShoppingListUseCase,
        itemCandidateSearcher: ItemCandidateSearcher,
        undoableRecipeAdditions: UndoableRecipeAdditions,
    ): AddRecipesInBulkViewModel = AddRecipesInBulkViewModel(
        getRecipeList = getRecipeListUseCase,
        getRecipe = getRecipeUseCase,
        addRecipesToShoppingSession = addRecipesToShoppingSessionUseCase,
        getPlannedShoppingList = getPlannedShoppingListUseCase,
        itemCandidateSearcher = itemCandidateSearcher,
        undoableRecipeAdditions = undoableRecipeAdditions,
    )

    @Provides
    fun provideOpenSourceLibraryListViewModel(openSourceLibraryCatalog: OpenSourceLibraryCatalog): OpenSourceLibraryListViewModel =
        OpenSourceLibraryListViewModel(openSourceLibraryCatalog)

    @Provides
    fun provideOpenSourceLicenseViewModelFactory(openSourceLibraryCatalog: OpenSourceLibraryCatalog): OpenSourceLicenseViewModelFactory =
        OpenSourceLicenseViewModelFactory { libraryId -> OpenSourceLicenseViewModel(libraryId, openSourceLibraryCatalog) }
}
