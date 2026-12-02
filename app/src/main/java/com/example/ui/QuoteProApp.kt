package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AccountSubscriptionScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.CreateQuoteScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.DocumentListScreen
import com.example.ui.screens.StoreProfileScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.CatalogViewModel
import com.example.ui.viewmodel.CreateQuoteViewModel
import com.example.ui.viewmodel.CustomersViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.StoreProfileViewModel
import com.example.ui.viewmodel.SubscriptionViewModel

/**
 * مسیرهای ناوبری اصلی و فرعی اپلیکیشن QuotePro.
 */
object QuoteProRoutes {
    const val DASHBOARD = "dashboard"
    const val DOCUMENTS = "documents"
    const val CUSTOMERS = "customers"
    const val CATALOG = "catalog"
    const val ACCOUNT = "account"
    const val ADMIN_PANEL = "admin_panel"
    const val STORE_PROFILE = "store_profile"
    const val CREATE_QUOTE = "create_quote"
    const val DOCUMENT_DETAIL = "document_detail/{documentId}"
    const val TEMPLATES = "templates?docId={docId}"

    fun documentDetail(documentId: String) = "document_detail/$documentId"
    fun templates(docId: String? = null) = if (docId != null) "templates?docId=$docId" else "templates"
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainNavItems = listOf(
    BottomNavItem(QuoteProRoutes.DASHBOARD, "داشبورد", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    BottomNavItem(QuoteProRoutes.DOCUMENTS, "اسناد", Icons.Filled.Description, Icons.Outlined.Description),
    BottomNavItem(QuoteProRoutes.CUSTOMERS, "مشتریان", Icons.Filled.Group, Icons.Outlined.Group),
    BottomNavItem(QuoteProRoutes.CATALOG, "کالاها", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    BottomNavItem(QuoteProRoutes.ACCOUNT, "حساب", Icons.Filled.ManageAccounts, Icons.Outlined.ManageAccounts)
)

/**
 * نقطه ورود رابط کاربری و مدیریت ناوبری ۱۰ صفحه اصلی QuotePro.
 */
@Composable
fun QuoteProApp() {
    val authViewModel: AuthViewModel = viewModel()
    val session by authViewModel.session.collectAsStateWithLifecycle()

    if (session == null || session?.isLoggedIn != true) {
        AuthScreen(viewModel = authViewModel)
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val currentRoute = currentDestination?.route

    val isAdminUser = session?.isAdmin == true
    val navItems = if (isAdminUser) {
        mainNavItems + BottomNavItem(
            QuoteProRoutes.ADMIN_PANEL,
            "ادمین",
            Icons.Filled.AdminPanelSettings,
            Icons.Outlined.AdminPanelSettings
        )
    } else {
        mainNavItems
    }

    val showMainChrome = currentRoute in setOf(
        QuoteProRoutes.DASHBOARD,
        QuoteProRoutes.DOCUMENTS,
        QuoteProRoutes.CUSTOMERS,
        QuoteProRoutes.CATALOG,
        QuoteProRoutes.ACCOUNT,
        QuoteProRoutes.ADMIN_PANEL
    )

    val dashboardViewModel: DashboardViewModel = viewModel()
    val storeProfileViewModel: StoreProfileViewModel = viewModel()
    val customersViewModel: CustomersViewModel = viewModel()
    val catalogViewModel: CatalogViewModel = viewModel()
    val documentsViewModel: DocumentsViewModel = viewModel()
    val createQuoteViewModel: CreateQuoteViewModel = viewModel()
    val subscriptionViewModel: SubscriptionViewModel = viewModel()
    val adminViewModel: AdminViewModel = viewModel()

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 840

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showMainChrome && !isExpandedWidth) {
                NavigationBar(
                    windowInsets = WindowInsets.navigationBars,
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    navItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showMainChrome && isExpandedWidth) {
                NavigationRail(
                    modifier = Modifier.statusBarsPadding()
                ) {
                    navItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = QuoteProRoutes.DASHBOARD
                ) {
                    composable(QuoteProRoutes.DASHBOARD) {
                        DashboardScreen(
                            viewModel = dashboardViewModel,
                            onCreateQuoteClick = { navController.navigate(QuoteProRoutes.CREATE_QUOTE) },
                            onDocumentClick = { docId -> navController.navigate(QuoteProRoutes.documentDetail(docId)) },
                            onSeeAllDocumentsClick = { navigateTopLevel(QuoteProRoutes.DOCUMENTS) },
                            onStoreProfileClick = { navController.navigate(QuoteProRoutes.STORE_PROFILE) },
                            onCustomersClick = { navigateTopLevel(QuoteProRoutes.CUSTOMERS) },
                            onCatalogClick = { navigateTopLevel(QuoteProRoutes.CATALOG) },
                            onTemplatesClick = { navController.navigate(QuoteProRoutes.templates()) },
                            onSubscriptionClick = { navigateTopLevel(QuoteProRoutes.ACCOUNT) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }

                    composable(QuoteProRoutes.DOCUMENTS) {
                        DocumentListScreen(
                            viewModel = documentsViewModel,
                            onDocumentClick = { docId -> navController.navigate(QuoteProRoutes.documentDetail(docId)) },
                            onCreateQuoteClick = { navController.navigate(QuoteProRoutes.CREATE_QUOTE) }
                        )
                    }

                    composable(QuoteProRoutes.CUSTOMERS) {
                        CustomersScreen(viewModel = customersViewModel)
                    }

                    composable(QuoteProRoutes.CATALOG) {
                        CatalogScreen(viewModel = catalogViewModel)
                    }

                    composable(QuoteProRoutes.ACCOUNT) {
                        AccountSubscriptionScreen(
                            viewModel = subscriptionViewModel,
                            onOpenStoreProfile = { navController.navigate(QuoteProRoutes.STORE_PROFILE) },
                            onOpenTemplates = { navController.navigate(QuoteProRoutes.templates()) },
                            onOpenAdminPanel = { navigateTopLevel(QuoteProRoutes.ADMIN_PANEL) }
                        )
                    }

                    composable(QuoteProRoutes.ADMIN_PANEL) {
                        AdminPanelScreen(
                            viewModel = adminViewModel
                        )
                    }

                    composable(QuoteProRoutes.STORE_PROFILE) {
                        StoreProfileScreen(
                            viewModel = storeProfileViewModel,
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable(QuoteProRoutes.CREATE_QUOTE) {
                        CreateQuoteScreen(
                            viewModel = createQuoteViewModel,
                            onBackClick = { navController.popBackStack() },
                            onDocumentCreated = { newDocId ->
                                navController.navigate(QuoteProRoutes.documentDetail(newDocId)) {
                                    popUpTo(QuoteProRoutes.CREATE_QUOTE) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(
                        route = QuoteProRoutes.DOCUMENT_DETAIL,
                        arguments = listOf(navArgument("documentId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("documentId").orEmpty()
                        DocumentDetailScreen(
                            documentId = docId,
                            viewModel = documentsViewModel,
                            onBackClick = { navController.popBackStack() },
                            onChooseTemplateClick = { id ->
                                navController.navigate(QuoteProRoutes.templates(id))
                            }
                        )
                    }

                    composable(
                        route = QuoteProRoutes.TEMPLATES,
                        arguments = listOf(
                            navArgument("docId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { backStackEntry ->
                        val docId = backStackEntry.arguments?.getString("docId")
                        TemplatesScreen(
                            viewModel = documentsViewModel,
                            targetDocumentId = docId,
                            onBackClick = { navController.popBackStack() },
                            onUpgradeSubscriptionClick = { navigateTopLevel(QuoteProRoutes.ACCOUNT) }
                        )
                    }
                }
            }
        }
    }
}
