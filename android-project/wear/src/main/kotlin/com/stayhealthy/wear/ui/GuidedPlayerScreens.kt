package com.stayhealthy.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Text
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.wear.session.OngoingStatusFormatter
import com.stayhealthy.wear.session.WorkoutSessionState

private val Accent = Color(0xFF7CFC9A)
private val RestAccent = Color(0xFF6EC6FF)
private val Muted = Color(0xFFB0B0B0)

/** Callbacks the Guided Player sends back to [com.stayhealthy.wear.service.WorkoutTimerService]. */
data class GuidedPlayerActions(
    val onStart: () -> Unit,
    val onCompleteRepSet: () -> Unit,
    val onAddRest: () -> Unit,
    val onSkipRest: () -> Unit,
    val onNextExercise: () -> Unit,
    val onPreviousExercise: () -> Unit,
    val onAbort: () -> Unit,
    val onReset: () -> Unit,
)

/**
 * Round-screen Guided Player: black background, large high-contrast text, swipe left/right to
 * switch exercises, tap anywhere to finish a REP set, big +15s / Skip buttons while resting.
 */
@Composable
fun GuidedPlayerApp(
    state: WorkoutSessionState,
    plan: WorkoutPlanPayload?,
    actions: GuidedPlayerActions,
) {
    var confirmingAbort by remember { mutableStateOf(false) }
    val isActive = state is WorkoutSessionState.WorkingTime ||
        state is WorkoutSessionState.WorkingRep ||
        state is WorkoutSessionState.Resting
    LaunchedEffect(isActive) { if (!isActive) confirmingAbort = false }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        when {
            confirmingAbort && isActive -> AbortConfirmScreen(
                onKeepGoing = { confirmingAbort = false },
                onConfirmAbort = {
                    confirmingAbort = false
                    actions.onAbort()
                },
            )

            state is WorkoutSessionState.Idle -> HomeScreen(plan = plan, onStart = actions.onStart)

            state is WorkoutSessionState.WorkingTime -> SwipeToSwitch(actions) {
                WorkingTimeScreen(state = state, onRequestStop = { confirmingAbort = true })
            }

            state is WorkoutSessionState.WorkingRep -> SwipeToSwitch(actions) {
                WorkingRepScreen(
                    state = state,
                    onCompleteSet = actions.onCompleteRepSet,
                    onRequestStop = { confirmingAbort = true },
                )
            }

            state is WorkoutSessionState.Resting -> SwipeToSwitch(actions) {
                RestingScreen(state = state, onAddRest = actions.onAddRest, onSkipRest = actions.onSkipRest)
            }

            state is WorkoutSessionState.Finished -> FinishedScreen(state = state, onDone = actions.onReset)
        }
    }
}

/** Horizontal swipe: left → next exercise, right → previous exercise. */
@Composable
private fun SwipeToSwitch(actions: GuidedPlayerActions, content: @Composable () -> Unit) {
    val thresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(actions) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onDragEnd = {
                        when {
                            totalDrag <= -thresholdPx -> actions.onNextExercise()
                            totalDrag >= thresholdPx -> actions.onPreviousExercise()
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        totalDrag += dragAmount
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun HomeScreen(plan: WorkoutPlanPayload?, onStart: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (plan == null) {
            BigText("Chưa có giáo án", size = 18.sp)
            Spacer(Modifier.height(6.dp))
            SmallText("Mở app điện thoại và bấm \"Gửi sang đồng hồ\"")
        } else {
            SmallText("Sẵn sàng tập")
            BigText(plan.planName, size = 20.sp, maxLines = 2)
            SmallText(GuidedPlayerPresentation.planSummary(plan))
            Spacer(Modifier.height(10.dp))
            WideChip(label = "Bắt đầu", onClick = onStart, primary = true)
        }
    }
}

@Composable
private fun WorkingTimeScreen(state: WorkoutSessionState.WorkingTime, onRequestStop: () -> Unit) {
    CountdownRing(
        fraction = GuidedPlayerPresentation.remainingFraction(state.remainingSec, state.totalDurationSec),
        color = Accent,
    )
    Column(
        modifier = Modifier.padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ExerciseDots(
            activeIndex = state.exerciseIndex,
            totalExercises = state.totalExercises,
            accentColor = Accent,
        )
        Spacer(Modifier.height(3.dp))
        SmallText(
            "${GuidedPlayerPresentation.exercisePosition(state.exerciseIndex, state.totalExercises)} · " +
                GuidedPlayerPresentation.setLabel(state.currentSet, state.exercise.sets),
        )
        BigText(state.exercise.name, size = 18.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        SegmentedSetBar(
            currentSet = state.currentSet,
            totalSets = state.exercise.sets,
            accentColor = Accent,
        )
        BigText(OngoingStatusFormatter.formatClock(state.remainingSec), size = 40.sp)
        StopChip(onClick = onRequestStop)
    }
}

@Composable
private fun WorkingRepScreen(
    state: WorkoutSessionState.WorkingRep,
    onCompleteSet: () -> Unit,
    onRequestStop: () -> Unit,
) {
    CountdownRing(
        fraction = GuidedPlayerPresentation.workoutProgressFraction(state.completedSets, state.totalSets),
        color = Accent.copy(alpha = 0.7f),
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(onCompleteSet) { detectTapGestures(onTap = { onCompleteSet() }) },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExerciseDots(
                activeIndex = state.exerciseIndex,
                totalExercises = state.totalExercises,
                accentColor = Accent,
            )
            Spacer(Modifier.height(3.dp))
            SmallText(
                "${GuidedPlayerPresentation.exercisePosition(state.exerciseIndex, state.totalExercises)} · " +
                    GuidedPlayerPresentation.setsSummary(state.completedSets, state.totalSets),
            )
            Spacer(Modifier.height(2.dp))
            BigText(state.exercise.name, size = 20.sp, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            SegmentedSetBar(
                currentSet = state.currentSet,
                totalSets = state.exercise.sets,
                accentColor = Accent,
            )
            Spacer(Modifier.height(4.dp))
            BigText(
                GuidedPlayerPresentation.repSetSummary(state.currentSet, state.exercise.sets, state.exercise),
                size = 16.sp,
                color = Accent,
            )
            Spacer(Modifier.height(4.dp))
            SmallText("Chạm màn hình khi xong hiệp")
            StopChip(onClick = onRequestStop)
        }
    }
}

@Composable
private fun RestingScreen(
    state: WorkoutSessionState.Resting,
    onAddRest: () -> Unit,
    onSkipRest: () -> Unit,
) {
    CountdownRing(
        fraction = GuidedPlayerPresentation.remainingFraction(state.remainingSec, state.totalRestSec),
        color = RestAccent,
    )
    Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ExerciseDots(
            activeIndex = state.nextExerciseIndex,
            totalExercises = state.totalExercises,
            accentColor = RestAccent,
        )
        Spacer(Modifier.height(3.dp))
        SmallText(
            "NGHỈ · ${GuidedPlayerPresentation.setsSummary(state.completedSets, state.totalSets)}",
            color = RestAccent,
        )
        Spacer(Modifier.height(3.dp))
        OverallProgressBar(
            fraction = GuidedPlayerPresentation.workoutProgressFraction(state.completedSets, state.totalSets),
            color = Accent,
        )
        BigText(OngoingStatusFormatter.formatClock(state.remainingSec), size = 36.sp)
        SmallText(GuidedPlayerPresentation.nextUpLabel(state.nextExercise, state.nextSet), maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(label = "+15s", onClick = onAddRest, primary = false, size = 54.dp)
            RoundButton(label = "Bỏ qua", onClick = onSkipRest, primary = true, size = 54.dp)
        }
    }
}

@Composable
private fun AbortConfirmScreen(onKeepGoing: () -> Unit, onConfirmAbort: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BigText("Dừng buổi tập?", size = 18.sp)
        SmallText("Các hiệp đã tập vẫn được lưu")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(label = "Tập tiếp", onClick = onKeepGoing, primary = true)
            RoundButton(label = "Dừng", onClick = onConfirmAbort, primary = false)
        }
    }
}

@Composable
private fun FinishedScreen(state: WorkoutSessionState.Finished, onDone: () -> Unit) {
    val result = state.result
    Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BigText(GuidedPlayerPresentation.finishedTitle(result.status), size = 22.sp, color = Accent)
        SmallText(result.planName, maxLines = 1)
        BigText(GuidedPlayerPresentation.setsSummary(result.completedSets, result.totalSets), size = 20.sp)
        SmallText(GuidedPlayerPresentation.durationLabel(result.totalDurationSec))
        Spacer(Modifier.height(10.dp))
        WideChip(label = "Xong", onClick = onDone, primary = true)
    }
}

@Composable
private fun CountdownRing(fraction: Float, color: Color) {
    CircularProgressIndicator(
        progress = fraction,
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp),
        indicatorColor = color,
        trackColor = Color(0xFF262626),
        strokeWidth = 5.dp,
    )
}

/**
 * Top exercise indicator: pill/dot row for <= 8 exercises (active exercise stretched into a pill),
 * or compact bar when a plan has many exercises so it never clips on the round top curve.
 */
@Composable
private fun ExerciseDots(activeIndex: Int, totalExercises: Int, accentColor: Color) {
    if (totalExercises <= 1) return
    if (totalExercises <= 8) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until totalExercises) {
                val isActive = i == activeIndex
                Box(
                    modifier = Modifier
                        .width(if (isActive) 14.dp else 5.dp)
                        .height(5.dp)
                        .clip(if (isActive) RoundedCornerShape(50) else CircleShape)
                        .background(if (isActive) accentColor else Color(0xFF4A4A4A)),
                )
            }
        }
    } else {
        val fraction = ((activeIndex + 1).toFloat() / totalExercises).coerceIn(0f, 1f)
        OverallProgressBar(fraction = fraction, color = accentColor)
    }
}

/** Segmented set bar: completed = accent, current = bright white, upcoming = dark track. */
@Composable
private fun SegmentedSetBar(currentSet: Int, totalSets: Int, accentColor: Color) {
    val statuses = GuidedPlayerPresentation.setStatuses(currentSet, totalSets)
    if (statuses.isEmpty()) return
    Row(
        modifier = Modifier
            .width(116.dp)
            .height(5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (status in statuses) {
            val segmentColor = when (status) {
                SetStepStatus.COMPLETED -> accentColor
                SetStepStatus.CURRENT -> Color.White
                SetStepStatus.UPCOMING -> Color(0xFF333333)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(segmentColor),
            )
        }
    }
}

/** Compact linear progress bar for overall workout progress (`completedSets / totalSets`). */
@Composable
private fun OverallProgressBar(fraction: Float, color: Color) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .width(84.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF2E2E2E)),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

@Composable
private fun BigText(
    text: String,
    size: TextUnit,
    color: Color = Color.White,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        color = color,
        fontSize = size,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SmallText(text: String, color: Color = Muted, maxLines: Int = 2) {
    Text(
        text = text,
        color = color,
        fontSize = 13.sp,
        textAlign = TextAlign.Center,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun StopChip(onClick: () -> Unit) {
    Spacer(Modifier.height(4.dp))
    Chip(
        onClick = onClick,
        label = { Text("Dừng", fontSize = 12.sp) },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = Modifier.height(32.dp),
    )
}

@Composable
private fun WideChip(label: String, onClick: () -> Unit, primary: Boolean) {
    Chip(
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        colors = if (primary) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun RoundButton(label: String, onClick: () -> Unit, primary: Boolean, size: Dp = 58.dp) {
    Button(
        onClick = onClick,
        colors = if (primary) ButtonDefaults.primaryButtonColors() else ButtonDefaults.secondaryButtonColors(),
        modifier = Modifier.size(size),
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}
