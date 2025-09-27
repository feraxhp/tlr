import androidx.compose.ui.window.ComposeUIViewController
import com.feraxhp.tlr.App
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController { App() }
