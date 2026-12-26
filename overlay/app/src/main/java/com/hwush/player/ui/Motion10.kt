package com.hwush.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- 1. Toggle squash

/** A switch whose thumb stretches and squashes as it slides across, then settles with a little bounce. */
@Composable
fun SquashSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "squash")
    val scheme = MaterialTheme.colorScheme
    val q = p.coerceIn(0f, 1f)
    val track = lerp(scheme.surfaceVariant, scheme.primary, q)
    val thumb = lerp(scheme.outline, scheme.onPrimary, q)
    val move = kotlin.math.sin(Math.PI.toFloat() * q).coerceAtLeast(0f)
    val thumbW = 20.dp + 12.dp * move
    val thumbH = 20.dp - 5.dp * move
    Box(modifier.size(52.dp, 32.dp).clip(CircleShape).background(track), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .offset(x = 6.dp + (40.dp - thumbW) * p)
                .size(thumbW, thumbH)
                .clip(CircleShape)
                .background(thumb),
        )
    }
}

// ---------------------------------------------------------------- 2. Hold to delete

/** A button you have to press and hold. A fill sweeps across, and the action fires when it is full. */
@Composable
fun HoldToConfirm(
    label: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMs: Int = 900,
    color: Color = MaterialTheme.colorScheme.error,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val confirm by rememberUpdatedState(onConfirm)
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .drawBehind { drawRect(color.copy(alpha = 0.28f), size = Size(size.width * progress.value, size.height)) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val job = scope.launch {
                        progress.animateTo(1f, tween(holdMs, easing = LinearEasing))
                        confirm()
                        progress.snapTo(0f)
                    }
                    waitForUpOrCancellation()
                    if (progress.value < 1f) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(220)) }
                    }
                }
            }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (progress.value > 0.02f) "Keep holding" else label, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

// ---------------------------------------------------------------- 3. Gliding tab

/** A bottom bar where one pill glides from tab to tab with a bounce. */
@Composable
internal fun GlidingNavBar(
    tabs: List<Tab>,
    isSelected: (Tab) -> Boolean,
    onClick: (Tab) -> Unit,
    containerColor: Color,
) {
    val sel = tabs.indexOfFirst(isSelected)
    val n = tabs.size.coerceAtLeast(1)
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(containerColor)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        val slot = maxWidth / n
        val x by animateDpAsState(slot * (if (sel < 0) 0 else sel), spring(dampingRatio = 0.62f, stiffness = 360f), label = "glide")
        val a by animateFloatAsState(if (sel < 0) 0f else 1f, tween(200), label = "glideAlpha")
        Box(
            Modifier
                .padding(top = 10.dp)
                .offset(x = x + (slot - 64.dp) / 2)
                .size(64.dp, 32.dp)
                .graphicsLayer { alpha = a }
                .clip(CircleShape)
                .background(scheme.primary.copy(alpha = 0.22f)),
        )
        Row(Modifier.fillMaxWidth().height(72.dp)) {
            tabs.forEachIndexed { i, t ->
                val on = i == sel
                val s by animateFloatAsState(if (on) 1.15f else 1f, spring(0.35f, 500f), label = "tabBounce")
                val c by animateColorAsState(if (on) scheme.primary else scheme.onSurfaceVariant, tween(180), label = "tabColor")
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick(t) }
                        .padding(top = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) {
                        Icon(t.icon, t.label, Modifier.graphicsLayer { scaleX = s; scaleY = s }, tint = c)
                    }
                    Text(t.label, style = MaterialTheme.typography.labelSmall, color = c, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 4. Menu from the button

/** A three dot button whose menu grows out of the button's corner with a springy pop. */
@Composable
fun MenuFromButton(items: List<Pair<String, () -> Unit>>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = !open }) { Icon(Icons.Rounded.MoreVert, "Menu") }
        if (open) {
            Popup(alignment = Alignment.TopEnd, onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { shown = true }
                AnimatedVisibility(
                    visible = shown,
                    enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 520f), transformOrigin = TransformOrigin(1f, 0f)) + fadeIn(tween(120)),
                ) {
                    Surface(shape = RoundedCornerShape(22.dp), tonalElevation = 6.dp, shadowElevation = 10.dp) {
                        Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 6.dp)) {
                            items.forEach { (label, action) ->
                                Text(
                                    label,
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { open = false; action() }
                                        .padding(horizontal = 22.dp, vertical = 13.dp),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 5. Skeleton handoff

/** A soft light sweeping across a placeholder. */
@Composable
fun Modifier.shimmer(): Modifier {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-400f, 1400f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "shimmerX")
    val base = MaterialTheme.colorScheme.onSurface
    return this.background(
        Brush.linearGradient(
            listOf(base.copy(alpha = 0.06f), base.copy(alpha = 0.16f), base.copy(alpha = 0.06f)),
            start = Offset(x, 0f),
            end = Offset(x + 400f, 200f),
        ),
    )
}

/** Placeholder song rows shown while the library loads. The real list fades in over them. */
@Composable
fun SkeletonRows(count: Int = 10) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Box(Modifier.width(140.dp).height(30.dp).clip(RoundedCornerShape(10.dp)).shimmer())
        Spacer(Modifier.height(20.dp))
        repeat(count) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).shimmer())
                Spacer(Modifier.width(14.dp))
                Column {
                    Box(Modifier.width(180.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).shimmer())
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(110.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).shimmer())
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 6. Button to progress

/** A pill button that shrinks into a round progress ring while it works, then grows back. */
@Composable
fun ProgressButton(label: String, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val w by animateDpAsState(if (busy) 48.dp else 150.dp, spring(dampingRatio = 0.7f, stiffness = 400f), label = "pbWidth")
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .size(w, 48.dp)
            .clip(CircleShape)
            .background(scheme.primary)
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (w < 80.dp) {
            CircularProgressIndicator(Modifier.size(24.dp), color = scheme.onPrimary, strokeWidth = 2.5.dp)
        } else {
            Text(label, color = scheme.onPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------- 7. Search unroll

/** A search icon that unrolls into a full search field, and rolls back up when closed. */
@Composable
fun UnrollSearch(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(value.isNotEmpty()) }
    val w by animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 300f), label = "unroll")
    val focus = remember { FocusRequester() }
    LaunchedEffect(open) {
        if (open) {
            delay(150)
            try { focus.requestFocus() } catch (_: Exception) {}
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(52.dp)) {
        val cur = 48.dp + (maxWidth - 48.dp) * w.coerceIn(0f, 1f)
        Row(
            Modifier
                .align(Alignment.CenterStart)
                .width(cur)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                if (open) onChange("")
                open = !open
            }) { Icon(if (open) Icons.Rounded.Close else Icons.Rounded.Search, if (open) "Close search" else "Search") }
            if (w > 0.2f) {
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f).padding(end = 12.dp).focusRequester(focus).graphicsLayer { alpha = w.coerceIn(0f, 1f) },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inner()
                        }
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 8. Drag tilt

/** The thing tilts in 3D toward your finger while you drag on it, then springs flat. It never takes the touch away from other gestures. */
@Composable
fun Modifier.dragTilt(maxDeg: Float = 9f): Modifier {
    val rx = remember { Animatable(0f) }
    val ry = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    return this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var done = false
                while (!done) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed) {
                        done = true
                    } else {
                        val nx = ((c.position.x / size.width.coerceAtLeast(1)) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                        val ny = ((c.position.y / size.height.coerceAtLeast(1)) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                        scope.launch {
                            ry.snapTo(nx * maxDeg)
                            rx.snapTo(-ny * maxDeg)
                        }
                    }
                }
                scope.launch { ry.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 180f)) }
                scope.launch { rx.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 180f)) }
            }
        }
        .graphicsLayer {
            rotationY = ry.value
            rotationX = rx.value
            cameraDistance = 14f * density
        }
}

// ---------------------------------------------------------------- 9. Elastic pull

/** When a list is pulled past its end it stretches with resistance, then snaps back like a rubber band. Put it before the scroll modifier. */
@Composable
fun Modifier.elasticPull(): Modifier {
    val off = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val conn = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val v = off.value
                if (source == NestedScrollSource.UserInput && v != 0f && available.y * v < 0f) {
                    val next = v + available.y * 0.6f
                    val flipped = next * v <= 0f
                    scope.launch { off.snapTo(if (flipped) 0f else next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) {
                    val next = (off.value + available.y * 0.35f).coerceIn(-240f, 240f)
                    scope.launch { off.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                off.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 260f))
                return Velocity.Zero
            }
        }
    }
    return this.nestedScroll(conn).graphicsLayer { translationY = off.value }
}

// ---------------------------------------------------------------- 10. Liquid heart

/** A heart that fills up like liquid with a wave on top. Draw it over the outline. */
@Composable
fun LiquidHeartFill(fav: Boolean, tint: Color, icon: ImageVector, modifier: Modifier = Modifier) {
    val fill by animateFloatAsState(
        if (fav) 1f else 0f,
        tween(if (fav) 700 else 260, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "liquid",
    )
    if (fill <= 0.001f) return
    Icon(
        icon,
        null,
        modifier
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawBehindContent(fill),
        tint = tint,
    )
}

private fun Modifier.drawBehindContent(fill: Float): Modifier = this.then(
    Modifier.drawWithContentCompat { size ->
        val w = size.width
        val h = size.height
        val y0 = h * (1f - fill)
        val amp = h * 0.07f * kotlin.math.sin(Math.PI.toFloat() * fill)
        val path = androidx.compose.ui.graphics.Path()
        path.moveTo(0f, 0f)
        path.lineTo(w, 0f)
        var x = w
        while (x >= 0f) {
            path.lineTo(x, y0 + amp * kotlin.math.sin((x / w) * 6.2831855f * 1.5f + fill * 25f))
            x -= w / 24f
        }
        path.close()
        path
    },
)

private fun Modifier.drawWithContentCompat(erase: (Size) -> androidx.compose.ui.graphics.Path): Modifier =
    this.drawWithContent {
        drawContent()
        drawPath(erase(size), Color.Black, blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
    }
