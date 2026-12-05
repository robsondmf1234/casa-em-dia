package br.com.casaemdia.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.casaemdia.R
import kotlinx.coroutines.delay

/** Pacifico (OFL, ver licenses/OFL-Pacifico.txt). */
private val Pacifico = FontFamily(Font(R.font.pacifico))

/** Pausa curta antes de escrever, para o primeiro quadro (fonte, layout) não roubar a animação. */
private const val START_DELAY_MS = 150L
private const val WRITE_DURATION_MS = 2_000

/** A casa ocupa ~1/3 desta área (viewport 24), na mesma posição em que ficaria o ícone da splash. */
private val HOUSE_CANVAS_SIZE = 288.dp
private const val VIEWPORT = 24f
private const val STROKE = 0.8f

// Contorno da casa (viewport 24x24), desenhado na ordem: telhado, depois paredes e porta.
private val ROOF = PathParser().parsePathString("M8.1,11.9L12,8.4l3.9,3.5").toPath()
private val BODY = PathParser().parsePathString("M9,11.2v4.6h2v-2.4h2v2.4h2v-4.6").toPath()

/**
 * Desenha o contorno da casa até [progress] (0..1), como uma caneta: primeiro o telhado e
 * depois o corpo, na proporção do comprimento de cada traço.
 */
private fun DrawScope.drawTracedHouse(progress: Float, color: Color) {
    if (progress <= 0f) return
    val roofMeasure = PathMeasure().apply { setPath(ROOF, false) }
    val bodyMeasure = PathMeasure().apply { setPath(BODY, false) }
    val total = roofMeasure.length + bodyMeasure.length
    var remaining = total * progress.coerceAtMost(1f)
    val stroke = Stroke(width = STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)

    scale(size.width / VIEWPORT, pivot = Offset.Zero) {
        listOf(roofMeasure, bodyMeasure).forEach { measure ->
            if (remaining <= 0f) return@forEach
            val segment = Path()
            measure.getSegment(0f, remaining.coerceAtMost(measure.length), segment, true)
            drawPath(segment, color, style = stroke)
            remaining -= measure.length
        }
    }
}
private const val HOLD_MS = 500L
private const val FADE_OUT_MS = 350

/**
 * Continuação da splash do sistema (que mostra só o fundo): o contorno da casa é traçado como
 * uma caneta enquanto o nome "Casa em Dia" é escrito em letra de mão da esquerda para a direita. Quando a escrita termina chama
 * [onWritten] (o app pode montar a tela de baixo durante a pausa); depois some e chama [onFinished].
 * As cores vêm de @color/splash_* (com variante night), as mesmas da splash do sistema.
 *
 * O progresso e a transparência são lidos só na fase de desenho (lambdas), então a animação
 * não recompõe a tela a cada quadro.
 */
@Composable
fun IntroSplash(
    onWritten: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val writeProgress = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        delay(START_DELAY_MS)
        // Velocidade quase constante, como uma escrita à mão, só suavizando início e fim.
        writeProgress.animateTo(1f, tween(WRITE_DURATION_MS, easing = EaseInOutSine))
        onWritten()
        delay(HOLD_MS)
        alpha.animateTo(0f, tween(FADE_OUT_MS))
        onFinished()
    }

    IntroSplashContent(
        writeProgress = { writeProgress.value },
        modifier = modifier.graphicsLayer { this.alpha = alpha.value },
    )
}

@Composable
private fun IntroSplashContent(writeProgress: () -> Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorResource(R.color.splash_background)),
    ) {
        val houseColor = colorResource(R.color.splash_icon)
        Canvas(
            modifier = Modifier
                .size(HOUSE_CANVAS_SIZE)
                .align(Alignment.Center),
        ) {
            drawTracedHouse(progress = writeProgress(), color = houseColor)
        }
        Text(
            text = stringResource(R.string.app_name),
            fontFamily = Pacifico,
            fontSize = 36.sp,
            color = colorResource(R.color.splash_icon),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 84.dp)
                .drawWithContent {
                    clipRect(right = size.width * writeProgress()) {
                        this@drawWithContent.drawContent()
                    }
                },
        )
    }
}

@Preview(name = "Intro - escrevendo")
@Composable
private fun IntroSplashWritingPreview() {
    IntroSplashContent(writeProgress = { 0.55f })
}

@Preview(name = "Intro - completa", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun IntroSplashDonePreview() {
    IntroSplashContent(writeProgress = { 1f })
}
