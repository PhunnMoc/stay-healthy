package com.stayhealthy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.FirebaseApp
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.services.AuthRepository
import com.stayhealthy.app.services.NutritionRepository
import com.stayhealthy.app.services.SquadRepository
import com.stayhealthy.app.services.UserProfileRepository
import com.stayhealthy.app.services.WorkoutPlanRepository
import com.stayhealthy.app.sync.WearOsBridge
import com.stayhealthy.app.ui.theme.StayHealthyColors
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class MainTab(
    val label: String,
    val headerTitle: String,
    val icon: ImageVector,
) {
    HOME("Trang chủ", "Trang chủ", Icons.Default.Home),
    WORKOUTS("Giáo án", "Giáo án tập", Icons.Default.PlayArrow),
    NUTRITION("Ăn uống", "Ăn uống & Calo", Icons.Default.Favorite),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StayHealthyApp(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isFirebaseReady = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty() ||
            runCatching { FirebaseApp.initializeApp(context) != null }.getOrDefault(false)
    }

    if (!isFirebaseReady) {
        FirebaseMissingConfigScreen(modifier = modifier)
        return
    }

    val authRepository = remember { AuthRepository() }
    val profileRepository = remember { UserProfileRepository() }
    val workoutPlanRepository = remember { WorkoutPlanRepository() }
    val nutritionRepository = remember { NutritionRepository() }
    val squadRepository = remember { SquadRepository() }
    val wearBridge = remember(context) { WearOsBridge(context) }

    val authUser by authRepository.observeAuthState()
        .collectAsStateWithLifecycle(initialValue = authRepository.currentUser())

    val currentUser = authUser
    if (currentUser == null) {
        AuthScreen(authRepository = authRepository, modifier = modifier)
        return
    }

    var profile by remember(currentUser.uid) { mutableStateOf<UserProfile?>(null) }
    var isProfileLoaded by remember(currentUser.uid) { mutableStateOf(false) }
    var showProfileEditor by remember(currentUser.uid) { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(currentUser.uid) {
        isProfileLoaded = false
        profileRepository.observeProfile(currentUser.uid)
            .catch { isProfileLoaded = true }
            .collect { fetched ->
                profile = fetched
                isProfileLoaded = true
            }
    }

    if (!isProfileLoaded) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val activeProfile = profile
    if (activeProfile == null || showProfileEditor) {
        ProfileScreen(
            userId = currentUser.uid,
            userEmail = currentUser.email,
            initialDisplayName = currentUser.displayName,
            existingProfile = activeProfile,
            isOnboarding = activeProfile == null,
            profileRepository = profileRepository,
            onSaved = { saved ->
                profile = saved
                showProfileEditor = false
            },
            onSignOut = { authRepository.signOut() },
            onBack = if (activeProfile != null) {
                { showProfileEditor = false }
            } else {
                null
            },
            modifier = modifier,
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                title = {
                    Column {
                        Text(
                            text = selectedTab.headerTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = activeProfile.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showProfileEditor = true }) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Hồ sơ & Mục tiêu",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = StayHealthyColors.SurfaceContainerLowest,
                    tonalElevation = 0.dp,
                ) {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val showMessage: (String) -> Unit = { message ->
            scope.launch {
                snackbarHostState.showSnackbar(message)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (selectedTab) {
                MainTab.HOME -> SquadTab(
                    profile = activeProfile,
                    squadRepository = squadRepository,
                    nutritionRepository = nutritionRepository,
                    onShowMessage = showMessage,
                )

                MainTab.WORKOUTS -> WorkoutsTab(
                    profile = activeProfile,
                    workoutPlanRepository = workoutPlanRepository,
                    watchSyncBridge = wearBridge,
                    onShowMessage = showMessage,
                )

                MainTab.NUTRITION -> NutritionTab(
                    profile = activeProfile,
                    nutritionRepository = nutritionRepository,
                    onShowMessage = showMessage,
                )
            }
        }
    }
}

@Composable
private fun FirebaseMissingConfigScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Thiếu cấu hình Firebase",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = "Vui lòng đặt file google-services.json vào android-project/app/google-services.json và build lại ứng dụng.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
