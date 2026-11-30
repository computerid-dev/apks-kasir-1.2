package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.services.LowStockNotifier
import com.example.ui.components.AiScannerDialog
import com.example.ui.components.DigitalReceiptDialog
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KasirKuTheme
import com.example.ui.theme.MoneyEmerald
import com.example.ui.theme.MoneyEmeraldBright
import com.example.ui.theme.MoneyEmeraldTint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.KasirViewModel

object KasirRoutes {
    const val POS = "pos"
    const val INVENTORY = "inventory"
    const val ANALYTICS = "analytics"
    const val SETTINGS = "settings"
}

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LowStockNotifier.ensureChannel(this)
        setContent {
            KasirKuTheme {
                KasirKuApp()
            }
        }
    }
}

@Composable
fun KasirKuApp(viewModel: KasirViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: KasirRoutes.POS

    val products by viewModel.products.collectAsStateWithLifecycle()
    val lowStockProducts by viewModel.lowStockProducts.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val movements by viewModel.stockMovements.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val cloudStatus by viewModel.cloudStatus.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val lastReceipt by viewModel.lastReceipt.collectAsStateWithLifecycle()
    val aiScanState by viewModel.aiScanState.collectAsStateWithLifecycle()
    val pairedPrinters by viewModel.pairedPrinters.collectAsStateWithLifecycle()
    val lastExport by viewModel.lastExport.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var showAiScanner by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusBanner()
    }

    val destinations = remember {
        listOf(
            NavDestination(
                route = KasirRoutes.POS,
                labelRes = R.string.nav_pos,
                selectedIcon = Icons.Rounded.PointOfSale,
                unselectedIcon = Icons.Outlined.PointOfSale,
                testTag = "nav_pos"
            ),
            NavDestination(
                route = KasirRoutes.INVENTORY,
                labelRes = R.string.nav_inventory,
                selectedIcon = Icons.Rounded.Inventory2,
                unselectedIcon = Icons.Outlined.Inventory2,
                testTag = "nav_inventory"
            ),
            NavDestination(
                route = KasirRoutes.ANALYTICS,
                labelRes = R.string.nav_analytics,
                selectedIcon = Icons.Rounded.Analytics,
                unselectedIcon = Icons.Outlined.Analytics,
                testTag = "nav_analytics"
            ),
            NavDestination(
                route = KasirRoutes.SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_settings"
            )
        )
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = if (dest.route == KasirRoutes.INVENTORY) lowStockProducts.size else 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(containerColor = StatusWarning) {
                                                    Text("$badgeCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MoneyEmeraldBright,
                                    selectedTextColor = MoneyEmeraldBright,
                                    indicatorColor = MoneyEmeraldTint,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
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
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.weight(0.1f))
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val badgeCount = if (dest.route == KasirRoutes.INVENTORY) lowStockProducts.size else 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(containerColor = StatusWarning) {
                                                    Text("$badgeCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MoneyEmeraldBright,
                                    selectedTextColor = MoneyEmeraldBright,
                                    indicatorColor = MoneyEmeraldTint,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = KasirRoutes.POS,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 900.dp)
                    ) {
                        composable(KasirRoutes.POS) {
                            PosScreen(
                                products = products,
                                cartItems = cartItems,
                                settings = settings,
                                todayRevenue = analytics.grossRevenue,
                                onAddToCart = viewModel::addToCart,
                                onDecrementCart = viewModel::decrementFromCart,
                                onRemoveCart = viewModel::removeFromCart,
                                onClearCart = viewModel::clearCart,
                                onCheckout = viewModel::checkout,
                                onOpenAiScanner = {
                                    viewModel.resetAiScanState()
                                    showAiScanner = true
                                },
                                onGoToInventory = { navigateTo(KasirRoutes.INVENTORY) },
                                onLoadStarterCatalog = viewModel::loadStarterCatalog
                            )
                        }

                        composable(KasirRoutes.INVENTORY) {
                            InventoryScreen(
                                products = products,
                                lowStockProducts = lowStockProducts,
                                movements = movements,
                                onAddProduct = viewModel::addProduct,
                                onUpdateProduct = viewModel::updateProduct,
                                onAdjustStock = viewModel::adjustStock,
                                onDeleteProduct = viewModel::deleteProduct,
                                onSendLowStockNotification = viewModel::triggerLowStockNotificationCheck,
                                onLoadStarterCatalog = viewModel::loadStarterCatalog
                            )
                        }

                        composable(KasirRoutes.ANALYTICS) {
                            AnalyticsScreen(
                                analytics = analytics,
                                selectedPeriod = selectedPeriod,
                                transactions = transactions,
                                lastExport = lastExport,
                                onSelectPeriod = viewModel::setAnalyticsPeriod,
                                onExportPdf = { viewModel.exportFinancialPdf(andShare = true) },
                                onExportExcel = { viewModel.exportExcelXlsx(andShare = true) },
                                onExportZip = { viewModel.exportCompleteZip(andShare = true) },
                                onSaveLastExportToUri = viewModel::saveLastExportToUri,
                                onViewReceipt = viewModel::viewReceipt,
                                onVoidTransaction = viewModel::voidTransaction
                            )
                        }

                        composable(KasirRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                cloudStatus = cloudStatus,
                                pairedPrinters = pairedPrinters,
                                onRefreshPrinters = viewModel::refreshPairedPrinters,
                                onSelectPrinter = viewModel::selectPrinter,
                                onChangePaperWidth = viewModel::setPrinterPaperWidth,
                                onPrintTestPage = viewModel::printBluetoothTestPage,
                                onToggleLowStockNotifications = viewModel::setLowStockNotificationsEnabled,
                                onTriggerLowStockTest = viewModel::triggerLowStockNotificationCheck,
                                onExportZipBackup = { viewModel.exportCompleteZip(andShare = true) },
                                onRestoreBackupUri = viewModel::restoreFromBackupUri,
                                onSaveStoreProfile = viewModel::updateStoreProfile
                            )
                        }
                    }

                    if (isBusy) {
                        LinearProgressIndicator(
                            color = MoneyEmerald,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                }
            }
        }
    }

    if (showAiScanner) {
        AiScannerDialog(
            aiState = aiScanState,
            onScanBitmap = viewModel::scanProductBitmap,
            onAddDetectedToCart = { det ->
                det.matchedCatalogProduct?.let { viewModel.addToCart(it) }
                showAiScanner = false
                viewModel.showMessage("${det.detectedName} ditambahkan ke keranjang.")
            },
            onSaveDetectedToCatalog = { det ->
                viewModel.addProduct(
                    sku = det.suggestedSku,
                    barcode = "",
                    name = det.detectedName,
                    category = det.suggestedCategory,
                    sellPrice = det.suggestedSellPrice,
                    costPrice = det.suggestedCostPrice,
                    stock = 10,
                    minStockAlert = 3,
                    unit = "pcs"
                )
                showAiScanner = false
            },
            onDismiss = { showAiScanner = false }
        )
    }

    lastReceipt?.let { txWithItems ->
        DigitalReceiptDialog(
            txWithItems = txWithItems,
            settings = settings,
            onPrintBluetooth = { viewModel.printReceiptToBluetooth(txWithItems) },
            onExportPdf = { viewModel.exportReceiptPdf(txWithItems) },
            onDismiss = viewModel::dismissLastReceipt
        )
    }
}
