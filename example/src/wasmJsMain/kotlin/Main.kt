@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.fromUrl
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

fun main() {
    val scope = MainScope()
    val analyzer = SudachiAnalyzer.fromUrl("./system.dic.gz")
    onSubmit(DEFAULT_TEXT) { text ->
        scope.launch {
            display("Analyzing…", true)
            try {
                display(analyze(analyzer, text), false)
            } catch (error: Exception) {
                display(error.message ?: "Could not analyze the text.", false)
            }
        }
    }
}

@JsFun("""(text, submit) => {
    const input = document.querySelector("input");
    input.value = text;
    input.form.onsubmit = event => {
        event.preventDefault();
        submit(input.value);
    };
    submit(text);
}""")
private external fun onSubmit(text: String, submit: (String) -> Unit)

@JsFun("""(result, busy) => {
    document.querySelector("button").disabled = busy;
    document.querySelector("pre").textContent = result;
}""")
private external fun display(result: String, busy: Boolean)
