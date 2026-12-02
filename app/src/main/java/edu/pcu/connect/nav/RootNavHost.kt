package edu.pcu.connect.nav

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import edu.pcu.connect.data.AppViewModel
import edu.pcu.connect.ui.home.MainScaffold
import edu.pcu.connect.ui.onboarding.OnboardingScreen
import edu.pcu.connect.ui.signin.SignInScreen

private const val MAIN = "main"

@Composable
fun RootNavHost(viewModel: AppViewModel) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Routes.SIGN_IN) {
        composable(Routes.SIGN_IN) {
            SignInScreen(
                onSignIn = viewModel::signIn,
                onSignedIn = {
                    val destination = if (viewModel.onboardingComplete) MAIN else Routes.ONBOARDING
                    navController.navigate(destination) {
                        popUpTo(Routes.SIGN_IN) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.ONBOARDING) {
            val user = viewModel.currentUser
            if (user != null) {
                OnboardingScreen(
                    user = user,
                    onComplete = { program, academicYear, emergencyContactName, emergencyContactPhone ->
                        val saved = viewModel.completeOnboarding(
                            program,
                            academicYear,
                            emergencyContactName,
                            emergencyContactPhone,
                        )
                        if (saved) {
                            navController.navigate(MAIN) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        }
                        saved
                    },
                )
            }
        }
        composable(MAIN) {
            MainScaffold(
                viewModel = viewModel,
                onSignOut = {
                    viewModel.signOut()
                    navController.navigate(Routes.SIGN_IN) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
    }
}
