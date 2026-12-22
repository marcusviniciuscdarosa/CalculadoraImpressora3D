package com.calc3d.app.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull

/**
 * Toque fora do campo em edição tira o foco dele: o teclado some e valem as mesmas formatações do botão enter.
 * O toque continua chegando ao botão ou item tocado; rolar a tela não tira o foco, e tocar em outro campo só
 * passa o foco adiante, sem o teclado piscar. Use na raiz de cada janela (tela ou diálogo).
 */
fun Modifier.clearFocusOnTapOutside(): Modifier = composed {
    val focus = LocalFocusManager.current
    val root = LocalView.current as? RootForTest
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { place[0] = it }.pointerInput(root) {
        awaitEachGesture {
            // passe inicial: roda antes do clique do botão, que assim já encontra o campo formatado
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            do {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
            } while (c.pressed)
            val at = place[0]?.takeIf { it.isAttached }?.localToRoot(down.position) ?: return@awaitEachGesture
            val fields = root?.semanticsOwner?.unmergedRootSemanticsNode?.textFields().orEmpty()
            if (fields.any { it.isFocused() } && fields.none { it.contains(at) }) focus.clearFocus()
        }
    }
}

private fun SemanticsNode.textFields(): List<SemanticsNode> =
    (if (config.contains(SemanticsActions.SetText)) listOf(this) else emptyList()) + children.flatMap { it.textFields() }

private fun SemanticsNode.isFocused() = config.getOrNull(SemanticsProperties.Focused) == true
private fun SemanticsNode.contains(p: Offset) = boundsInRoot.contains(p)

/** AlertDialog do app: igual ao do Material, com [clearFocusOnTapOutside]. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null, icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null, text: @Composable (() -> Unit)? = null,
) = MaterialAlertDialog(
    onDismissRequest = onDismissRequest, confirmButton = confirmButton, modifier = modifier.clearFocusOnTapOutside(),
    dismissButton = dismissButton, icon = icon, title = title, text = text,
)
