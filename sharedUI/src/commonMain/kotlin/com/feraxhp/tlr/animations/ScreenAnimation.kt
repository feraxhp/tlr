package com.feraxhp.tlr.animations

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
//import cafe.adriel.voyager.navigator.Navigator
//import cafe.adriel.voyager.transitions.ScreenTransition
//
//
//@Composable
//fun ScreenAnimation(navigator: Navigator) {
//    val transitionType = LocalTransitionManager.current
//
//    ScreenTransition(
//        navigator = navigator,
//        transition = {
//            if (transitionType.type == TransitionType.Fade) {
//                fadeIn(animationSpec = tween(500)) togetherWith fadeOut(animationSpec = tween(500))
//            } else {
//                ContentTransform(EnterTransition.None, ExitTransition.None)
//            }
//        },
//        content = { screen ->
//            if (transitionType.type == TransitionType.Circular) {
//                CircularRevealTransition( screen, transitionType.offset )
//            } else {
//                screen.Content()
//            }
//        }
//    )
//}