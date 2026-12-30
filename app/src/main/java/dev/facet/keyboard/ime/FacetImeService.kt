package dev.facet.keyboard.ime

import android.content.ClipboardManager
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.facet.keyboard.domain.*
import dev.facet.keyboard.ui.KeyboardScreen
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class FacetImeService : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore = ViewModelStore()
    override val savedStateRegistry get() = savedState.savedStateRegistry

    private val layouts: LayoutRepository by inject()
    private val themes: ThemeRepository by inject()
    private val clipboardHistory: ClipboardRepository by inject()
    private val prefs: PrefsRepository by inject()
    private val clipboardManager by lazy { getSystemService(ClipboardManager::class.java) }
    private val onClipChanged = ClipboardManager.OnPrimaryClipChangedListener {
        val clip = clipboardManager.primaryClip ?: return@OnPrimaryClipChangedListener
        // Password managers mark secrets with this extra; never store those.
        val secret = clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
        val text = clip.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (!secret && !text.isNullOrBlank() && text.length <= 10_000) viewModel.capture(text)
    }
    private val viewModel by lazy {
        ViewModelProvider(this, viewModelFactory {
            initializer { KeyboardViewModel(layouts, themes, snippets, clipboardHistory, prefs, words) }
        })[KeyboardViewModel::class.java]
    }
    private val snippets: SnippetRepository by inject()
    private val words: WordRepository by inject()
    private val editor by lazy { EditorController(this, viewModel) }

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        clipboardManager.addPrimaryClipChangedListener(onClipChanged)
        lifecycleScope.launch { viewModel.effects.collect { editor.apply(it) } }
    }

    override fun onCreateInputView(): View {
        // Compose resolves owners from the window root, so set them there.
        window.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeViewModelStoreOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { KeyboardScreen(viewModel) }
        }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val password = info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            )
        val private = info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        editor.reset()
        val smart = info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT && !password &&
            info.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0 &&
            variation !in setOf(
                InputType.TYPE_TEXT_VARIATION_URI,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_FILTER,
            )
        viewModel.startInput(info.packageName.orEmpty(), password || private, smart)
        readText()
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        readText()
    }

    private fun readText() {
        if (viewModel.state.value.smart) {
            viewModel.onText(currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty())
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        clipboardManager.removePrimaryClipChangedListener(onClipChanged)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
        super.onDestroy()
    }
}
