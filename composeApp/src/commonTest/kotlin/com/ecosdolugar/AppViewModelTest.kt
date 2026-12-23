package com.ecosdolugar

import com.ecosdolugar.auth.GoogleAuthResult
import com.ecosdolugar.auth.GoogleAuthService
import com.ecosdolugar.data.RemoteAccountProfile
import com.ecosdolugar.data.RouteDataSource
import com.ecosdolugar.localization.AppLanguage
import com.ecosdolugar.model.Category
import com.ecosdolugar.model.Difficulty
import com.ecosdolugar.model.GuideAuthor
import com.ecosdolugar.model.GuideProfileInfo
import com.ecosdolugar.model.LocalizedText
import com.ecosdolugar.model.ReportReason
import com.ecosdolugar.model.ReportTarget
import com.ecosdolugar.model.RouteItem
import com.ecosdolugar.model.RouteReview
import com.ecosdolugar.model.RouteStop
import com.ecosdolugar.model.FieldEnigma
import com.ecosdolugar.payment.RoutePaymentService
import com.ecosdolugar.payment.RoutePurchaseToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val auth = FakeAuth()
    private val data = FakeData()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val payments = FakePaymentService()

    private fun viewModel() = AppViewModel(auth, data, payments)

    private fun session(
        profileComplete: Boolean = true,
        displayNameSet: Boolean = true,
        isGuide: Boolean = false
    ) = GoogleAuthResult.Success(
        googleId = "user-1",
        email = "ana@example.com",
        displayName = "Ana",
        photoUrl = null,
        idToken = "",
        accessToken = "token",
        refreshToken = "refresh",
        characterId = "meiga",
        displayNameSet = displayNameSet,
        profileComplete = profileComplete,
        isGuideAccount = isGuide
    )

    @Test
    fun withoutStoredSessionShowsWelcomeAndLoadsPublicRoutes() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val state = viewModel().state.value
        assertEquals(NavigationScreen.WELCOME, state.screen)
        assertEquals(data.routes.map { it.id }, state.routes.map { it.id })
        assertNull(state.accessToken)
    }

    @Test
    fun restoredCompleteSessionGoesToCatalogWithRemoteProgress() {
        auth.restoreResult = session()
        data.savedIds = setOf("route-x")
        data.routes = listOf(fixtureRoute("ruta-1").copy(stops = listOf(stopWithChallenge("stop-1", "challenge-1"))))
        data.challengeScores = mapOf("challenge-1" to 300)
        val state = viewModel().state.value
        assertEquals(NavigationScreen.CATALOG, state.screen)
        assertEquals("token", state.accessToken)
        assertEquals(setOf("route-x"), state.userProfile.savedRouteIds)
        assertEquals(300, state.userProfile.stopScores["stop-1"])
        assertEquals(300, state.userProfile.totalScore)
    }

    @Test
    fun restoredSessionWithoutDisplayNameAsksForIt() {
        auth.restoreResult = session(profileComplete = false, displayNameSet = false)
        assertEquals(NavigationScreen.DISPLAY_NAME, viewModel().state.value.screen)
    }

    @Test
    fun cancelledSignInStaysOnWelcomeAndClearsLoading() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        auth.signInResult = GoogleAuthResult.Cancelled
        val vm = viewModel()
        vm.beginGoogleSignIn(NavigationScreen.CHARACTER_SELECTION)
        assertEquals(NavigationScreen.WELCOME, vm.state.value.screen)
        assertNull(vm.state.value.googleSignInLoadingFor)
    }

    @Test
    fun failedSignInShowsErrorOnTheMatchingButton() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        auth.signInResult = GoogleAuthResult.Error("boom")
        val vm = viewModel()
        vm.beginGoogleSignIn(NavigationScreen.GUIDE_DASHBOARD)
        assertEquals("boom", vm.state.value.guideSignInError)
        assertNull(vm.state.value.googleSignInError)
    }

    @Test
    fun guideSignInMarksAccountAsGuide() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        auth.signInResult = session(profileComplete = false)
        val vm = viewModel()
        vm.beginGoogleSignIn(NavigationScreen.GUIDE_DASHBOARD)
        assertEquals(NavigationScreen.GUIDE_WELCOME, vm.state.value.screen)
        assertTrue(vm.state.value.userProfile.isGuideAccount)
    }

    @Test
    fun returningGuideSignInGoesToDashboardWithoutOnboarding() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        auth.signInResult = session(isGuide = true)
        val vm = viewModel()
        vm.beginGoogleSignIn(NavigationScreen.GUIDE_DASHBOARD)
        assertEquals(NavigationScreen.GUIDE_DASHBOARD, vm.state.value.screen)
    }

    @Test
    fun guideAccountSigningInAsTravelerRepeatsNameStep() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        auth.signInResult = session(isGuide = true)
        val vm = viewModel()
        vm.beginGoogleSignIn(NavigationScreen.CHARACTER_SELECTION)
        assertEquals(NavigationScreen.DISPLAY_NAME, vm.state.value.screen)
        assertFalse(vm.state.value.userProfile.isGuideAccount)
    }

    @Test
    fun travelerAccountSigningInAsGuideRepeatsWelcome() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        auth.signInResult = session(profileComplete = true, isGuide = false)
        val vm = viewModel()
        vm.beginGoogleSignIn(NavigationScreen.GUIDE_DASHBOARD)
        assertEquals(NavigationScreen.GUIDE_WELCOME, vm.state.value.screen)
        assertTrue(vm.state.value.userProfile.isGuideAccount)
    }

    @Test
    fun restoredGuideSessionGoesToDashboard() {
        auth.restoreResult = session(isGuide = true)
        assertEquals(NavigationScreen.GUIDE_DASHBOARD, viewModel().state.value.screen)
    }

    @Test
    fun signOutResetsProgressEvenWhenRemoteLogoutFails() = runTest {
        auth.restoreResult = session()
        val vm = viewModel()
        vm.solveEnigma("stop-1", attempts = 1)
        auth.signOutError = IllegalStateException("offline")
        vm.signOut()
        val state = vm.state.value
        assertEquals(NavigationScreen.WELCOME, state.screen)
        assertNull(state.accessToken)
        assertTrue(state.userProfile.solvedEnigmaIds.isEmpty())
        assertEquals(0, state.userProfile.totalScore)
        assertEquals("offline", vm.messages.first())
    }

    @Test
    fun deleteAccountRemovesRemoteDataAndSignsOut() = runTest {
        auth.restoreResult = session()
        val vm = viewModel()
        vm.deleteAccount()
        val state = vm.state.value
        assertEquals(listOf("user-1"), data.deletedAccounts)
        assertEquals(NavigationScreen.WELCOME, state.screen)
        assertNull(state.accessToken)
        assertFalse(state.isDeletingAccount)
    }

    @Test
    fun deleteAccountFailureKeepsSession() = runTest {
        auth.restoreResult = session()
        data.deleteAccountError = IllegalStateException("sin red")
        val vm = viewModel()
        vm.deleteAccount()
        val state = vm.state.value
        assertEquals("token", state.accessToken)
        assertFalse(state.isDeletingAccount)
        assertEquals("sin red", vm.messages.first())
    }

    @Test
    fun reportContentSendsReportForSignedInUser() {
        auth.restoreResult = session()
        val vm = viewModel()
        vm.reportContent(ReportTarget.ROUTE, "ruta-1", ReportReason.SPAM)
        assertEquals(listOf(Triple(ReportTarget.ROUTE, "ruta-1", ReportReason.SPAM)), data.reports)
    }

    @Test
    fun blockingGuideHidesTheirRoutes() {
        auth.restoreResult = session()
        val vm = viewModel()
        assertEquals(2, vm.state.value.routes.size)
        vm.blockUser("guide-1")
        assertEquals(listOf("guide-1"), data.newBlocks)
        assertTrue(vm.state.value.routes.isEmpty())
        assertEquals(setOf("guide-1"), vm.state.value.blockedUserIds)
    }

    @Test
    fun blockedGuidesAreFilteredWhenLoadingData() {
        data.blockedIds = setOf("guide-1")
        auth.restoreResult = session()
        assertTrue(viewModel().state.value.routes.isEmpty())
    }

    @Test
    fun savedRouteChangesAreSyncedInOrder() {
        auth.restoreResult = session()
        val vm = viewModel()
        vm.toggleSavedRoute("a")
        vm.toggleSavedRoute("b")
        vm.toggleSavedRoute("a")
        assertEquals(setOf("b"), vm.state.value.userProfile.savedRouteIds)
        assertEquals(listOf(setOf("a"), setOf("a", "b"), setOf("b")), data.syncedSavedIds)
    }

    @Test
    fun visitorsDoNotSyncSavedRoutes() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val vm = viewModel()
        vm.toggleSavedRoute("a")
        assertEquals(setOf("a"), vm.state.value.userProfile.savedRouteIds)
        assertTrue(data.syncedSavedIds.isEmpty())
    }

    @Test
    fun solvingTheSameEnigmaTwiceScoresOnce() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val vm = viewModel()
        vm.solveEnigma("stop-1", 1)
        vm.solveEnigma("stop-1", 2)
        // Llegada (Meiga: 50) + prueba resuelta a la primera (100), sin repetir puntos.
        assertEquals(150, vm.state.value.userProfile.totalScore)
    }

    @Test
    fun solvingPublishesPointsGainOnce() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val vm = viewModel()
        vm.solveEnigma("stop-1", 1)
        // Llegada (50) + prueba resuelta a la primera (100).
        assertEquals(PointsGain(150, 1), vm.state.value.pointsGain)
    }

    @Test
    fun consumePointsGainClearsIt() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val vm = viewModel()
        vm.solveEnigma("stop-1", 1)
        assertEquals(PointsGain(150, 1), vm.state.value.pointsGain)
        vm.consumePointsGain()
        assertEquals(null, vm.state.value.pointsGain)
    }


    @Test
    fun completingRoutePublishesRouteBonusSeparately() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val route = fixtureRoute("ruta-1").copy(stops = listOf(stopWithChallenge("stop-1", "challenge-1")))
        val vm = viewModel()
        vm.startExpedition(route)
        vm.solveEnigma("stop-1", 1)
        val bonus = com.ecosdolugar.model.routeCompletionPoints(vm.state.value.userProfile.effectiveCharacterId)
        assertEquals(PointsGain(bonus, 1), vm.state.value.routeBonusGain)
        assertEquals(PointsGain(150, 1), vm.state.value.pointsGain)
        vm.consumeRouteBonusGain()
        assertEquals(null, vm.state.value.routeBonusGain)
    }

    @Test
    fun failedOptionalLoadsDoNotBreakRouteLoading() {
        auth.restoreResult = session()
        data.failReviews = true
        data.failProfiles = true
        val state = viewModel().state.value
        assertEquals(data.routes.map { it.id }, state.routes.map { it.id })
        assertTrue(state.routeReviews.isEmpty())
        assertTrue(state.guideProfiles.isEmpty())
    }

    @Test
    fun routeLoadFailureIsReportedAsMessage() = runTest {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        data.failRoutes = true
        val vm = viewModel()
        assertEquals("sin red", vm.messages.first())
    }

    @Test
    fun profaneDisplayNameIsRejectedWithoutCallingTheServer() {
        auth.restoreResult = session(profileComplete = false, displayNameSet = false)
        val vm = viewModel()
        vm.onDisplayNameDraftChanged("fuck")
        vm.submitDisplayName(requiredMessage = "requerido")
        assertEquals("Ese nombre contiene palabras no permitidas.", vm.state.value.displayNameError)
        assertTrue(data.savedNames.isEmpty())
        assertFalse(vm.state.value.isSavingDisplayName)
    }

    @Test
    fun validDisplayNameIsSavedAndMovesToCharacterSelection() {
        auth.restoreResult = session(profileComplete = false, displayNameSet = false)
        val vm = viewModel()
        vm.onDisplayNameDraftChanged("  Xoán  ")
        vm.submitDisplayName(requiredMessage = "requerido")
        assertEquals(listOf("Xoán"), data.savedNames)
        assertEquals(NavigationScreen.CHARACTER_SELECTION, vm.state.value.screen)
        assertEquals("Xoán", vm.state.value.userProfile.name)
    }

    @Test
    fun mapNavigationRemembersWhereToReturn() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        val vm = viewModel()
        val route = data.routes.first()
        vm.startExpedition(route)
        assertEquals(NavigationScreen.MAP, vm.state.value.screen)
        assertTrue(vm.state.value.mapIsExpedition)
        vm.closeMap()
        assertEquals(NavigationScreen.DETAIL, vm.state.value.screen)
        assertFalse(vm.state.value.mapIsExpedition)
    }

    @Test
    fun appWorksWithoutAnyRoutes() {
        auth.restoreResult = GoogleAuthResult.NoStoredSession
        data.routes = emptyList()
        val vm = viewModel()
        assertEquals(NavigationScreen.WELCOME, vm.state.value.screen)
        assertTrue(vm.state.value.routes.isEmpty())
        assertNull(vm.state.value.selectedRoute)
    }

    @Test
    fun purchaseVerifiesTokenAndUnlocksRoute() {
        val paid = fixtureRoute("ruta-pago").copy(priceCents = 199)
        auth.restoreResult = session()
        data.routes = listOf(paid)
        payments.purchaseResult = RoutePurchaseToken("ruta-pago", "route_tier_199", "token-compra")
        val vm = viewModel()
        data.purchasedIds = setOf("ruta-pago")

        vm.purchaseRoute(paid)

        assertEquals(listOf("token-compra"), data.verifiedTokens)
        assertTrue("ruta-pago" in vm.state.value.purchasedRouteIds)
        assertFalse(vm.state.value.isPurchasingRoute)
    }

    @Test
    fun cancelledPurchaseDoesNotCallServer() {
        val paid = fixtureRoute("ruta-pago").copy(priceCents = 199)
        auth.restoreResult = session()
        data.routes = listOf(paid)
        payments.purchaseResult = null
        val vm = viewModel()

        vm.purchaseRoute(paid)

        assertTrue(data.verifiedTokens.isEmpty())
        assertFalse(vm.state.value.isPurchasingRoute)
    }

    @Test
    fun pendingPurchaseStaysLocalUntilGoogleConfirmsConsumption() {
        val pending = RoutePurchaseToken("ruta-pago", "route_tier_199", "token-pendiente")
        payments.pending += pending
        data.consumeResult = false
        auth.restoreResult = session()

        viewModel()

        assertEquals(listOf("token-pendiente"), data.verifiedTokens)
        assertTrue(payments.verified.isEmpty())
    }

    @Test
    fun pendingPurchaseIsClearedOnceConsumed() {
        val pending = RoutePurchaseToken("ruta-pago", "route_tier_199", "token-pendiente")
        payments.pending += pending
        data.consumeResult = true
        auth.restoreResult = session()

        viewModel()

        assertEquals(listOf("token-pendiente"), payments.verified)
    }
}

private class FakePaymentService : RoutePaymentService {
    var purchaseResult: RoutePurchaseToken? = null
    val pending = mutableListOf<RoutePurchaseToken>()
    val verified = mutableListOf<String>()

    override suspend fun purchase(routeId: String, productId: String, accountId: String) = purchaseResult
    override suspend fun unverifiedPurchases(): List<RoutePurchaseToken> = pending.toList()
    override fun markVerified(purchaseToken: String) {
        verified += purchaseToken
    }
}

private fun stopWithChallenge(id: String, challengeId: String) = RouteStop(
    id = id,
    order = 1,
    title = LocalizedText.EMPTY,
    subtitle = LocalizedText.EMPTY,
    locationName = LocalizedText.EMPTY,
    story = LocalizedText.EMPTY,
    historicalNote = LocalizedText.EMPTY,
            enigma = FieldEnigma(question = LocalizedText.EMPTY, hint = LocalizedText.EMPTY, answer = LocalizedText.EMPTY),
    audioDuration = "",
    latitude = 0.0,
    longitude = 0.0,
    mapPositionX = 0f,
    mapPositionY = 0f,
    challengeId = challengeId
)

private fun fixtureRoute(id: String) = RouteItem(
    id = id,
    title = LocalizedText.of(AppLanguage.SPANISH, "Ruta $id"),
    subtitle = LocalizedText.EMPTY,
    description = LocalizedText.EMPTY,
    location = "",
    region = "",
    imageUrl = "",
    stopsCount = 0,
    duration = "",
    distance = "",
    difficulty = Difficulty.FACIL,
    categories = listOf(Category.HISTORIA),
    audioTag = "",
    tomoRef = "",
    guide = GuideAuthor(id = "guide-1", name = "Guía", title = "", bio = ""),
    overviewFeatures = emptyList(),
    stops = emptyList()
)

private class FakeAuth : GoogleAuthService {
    var restoreResult: GoogleAuthResult = GoogleAuthResult.NoStoredSession
    var signInResult: GoogleAuthResult = GoogleAuthResult.Cancelled
    var signOutError: Exception? = null
    var guideAccountSet = false

    override suspend fun signInWithGoogle() = signInResult
    override suspend fun restoreSession() = restoreResult
    override suspend fun saveDisplayName(displayName: String) = Unit
    override suspend fun completeGuideProfile(displayName: String) = Unit
    override suspend fun saveProfile(displayName: String, characterId: String?) = Unit
    override suspend fun setGuideAccount(isGuideAccount: Boolean) {
        guideAccountSet = isGuideAccount
    }

    override suspend fun signOut(accessToken: String?) {
        signOutError?.let { throw it }
    }

    var refreshedToken: String? = null
    override suspend fun refreshAccessToken(): String? = refreshedToken
}

private class FakeData : RouteDataSource {
    var routes: List<RouteItem> = listOf(fixtureRoute("ruta-1"), fixtureRoute("ruta-2"))
    var savedIds: Set<String> = emptySet()
    var challengeScores: Map<String, Int> = emptyMap()
    var completedChallengesCount = 0
    var failReviews = false
    var failProfiles = false
    var failRoutes = false
    val syncedSavedIds = mutableListOf<Set<String>>()
    val savedNames = mutableListOf<String>()
    var purchasedIds: Set<String> = emptySet()
    var consumeResult = true
    val verifiedTokens = mutableListOf<String>()

    override suspend fun loadPurchasedRouteIds(accessToken: String): Set<String> = purchasedIds

    override suspend fun verifyRoutePurchase(
        routeId: String,
        productId: String,
        purchaseToken: String,
        accessToken: String
    ): Boolean {
        verifiedTokens += purchaseToken
        return consumeResult
    }

    override suspend fun loadRoutes(accessToken: String?): List<RouteItem> {
        if (failRoutes) throw IllegalStateException("sin red")
        return routes
    }

    override suspend fun loadRouteReviews(accessToken: String?): List<RouteReview> {
        if (failReviews) throw IllegalStateException("reviews")
        return emptyList()
    }

    override suspend fun loadGuideProfiles(guideIds: List<String>, accessToken: String): List<GuideProfileInfo> {
        if (failProfiles) throw IllegalStateException("profiles")
        return emptyList()
    }

    override suspend fun saveRoute(route: RouteItem, status: String, accessToken: String) = route.copy(status = status)
    override suspend fun saveChallengeProgress(
        userId: String, challengeId: String, attempts: Int, score: Int, completed: Boolean, accessToken: String
    ) = Unit

    override suspend fun saveRouteReview(
        userId: String, routeId: String, guideId: String, routeRating: Int, guideRating: Int,
        comment: String, accessToken: String
    ) = Unit

    override suspend fun loadCompletedChallenges(accessToken: String): Set<String> = emptySet()
    override suspend fun loadChallengeScores(accessToken: String): Map<String, Int> = challengeScores
    override suspend fun loadCompletedChallengesCount() = completedChallengesCount
    override suspend fun saveDisplayName(userId: String, displayName: String, accessToken: String) {
        savedNames += displayName
    }

    override suspend fun loadAccountProfile(userId: String, accessToken: String): RemoteAccountProfile? = null
    override suspend fun saveCharacter(userId: String, characterId: String, accessToken: String) = Unit

    override suspend fun saveGuideProfile(
        userId: String, displayName: String, bio: String, avatarUrl: String?, accessToken: String
    ): String? = null

    override suspend fun loadSavedRouteIds(userId: String, accessToken: String) = savedIds
    override suspend fun saveSavedRouteIds(
        userId: String, displayName: String, routeIds: Set<String>, accessToken: String
    ) {
        syncedSavedIds += routeIds
    }

    override suspend fun signOut(accessToken: String) = Unit

    var deleteAccountError: Exception? = null
    val deletedAccounts = mutableListOf<String>()
    val reports = mutableListOf<Triple<ReportTarget, String, ReportReason>>()
    var blockedIds: Set<String> = emptySet()
    val newBlocks = mutableListOf<String>()

    override suspend fun deleteAccount(userId: String, accessToken: String) {
        deleteAccountError?.let { throw it }
        deletedAccounts += userId
    }

    override suspend fun reportContent(
        reporterId: String, targetType: ReportTarget, targetId: String, reason: ReportReason, accessToken: String
    ) {
        reports += Triple(targetType, targetId, reason)
    }

    override suspend fun loadBlockedUserIds(accessToken: String): Set<String> = blockedIds

    override suspend fun blockUser(blockerId: String, blockedId: String, accessToken: String) {
        newBlocks += blockedId
    }
}
