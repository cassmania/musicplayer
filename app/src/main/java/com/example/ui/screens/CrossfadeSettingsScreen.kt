package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.LanguageMode
import com.example.playback.CrossfadeMath
import com.example.playback.CrossfadeStatus
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CrossfadeSettingsScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onToggleCrossfade: (Boolean) -> Unit,
  onCrossfadeDurationMsChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val s = state.settings
  val skin = LocalMacAmpSkin.current
  val accent = skin.accent
  val focusManager = LocalFocusManager.current

  val durationMs = CrossfadeMath.clampDurationMs(s.crossfadeDurationMs)
  var exactInputText by remember { mutableStateOf(durationMs.toString()) }

  LaunchedEffect(durationMs) {
    if (exactInputText != durationMs.toString()) {
      exactInputText = durationMs.toString()
    }
  }

  val parsedInputMs = CrossfadeMath.parseValidatedDurationMs(exactInputText)
  val isInputInvalid = exactInputText.isNotEmpty() && parsedInputMs == null

  fun applyExactInput() {
    val valid = CrossfadeMath.parseValidatedDurationMs(exactInputText)
    if (valid != null) {
      onCrossfadeDurationMsChange(valid)
      focusManager.clearFocus()
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    SubScreenTopBar(
      title = if (isEn) "Crossfade Settings" else "크로스페이드 상세 설정",
      onBack = onBack,
      onGoHome = onGoHome,
      trailingContent = {
        IconButton(
          onClick = { onCrossfadeDurationMsChange(CrossfadeMath.DEFAULT_DURATION_MS) },
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .testTag("crossfade_menu_reset_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = if (isEn) "Reset to 4000 ms" else "기본값(4000 ms)으로 초기화",
            tint = TextPrimary,
          )
        }
      },
    )

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 18.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Master Enable Card
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
            .clickable { onToggleCrossfade(!s.crossfadeEnabled) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(42.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(accent.copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(24.dp),
          )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
          Text(
            text = if (isEn) "Equal-Power Crossfade" else "등전력 크로스페이드",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text =
              when {
                !s.crossfadeEnabled ->
                  if (isEn) "Disabled · Configure millisecond timing ready for activation"
                  else "비활성 · 활성화 시 적용될 밀리초(ms) 전환 길이를 미리 설정할 수 있습니다"
                s.gaplessEnabled ->
                  if (isEn) "Active with Gapless Clipping · ${durationMs} ms overlap"
                  else "갭리스 클리핑과 함께 작동 중 · ${durationMs} ms 오버랩"
                else ->
                  if (isEn) "Active · Smooth ${durationMs} ms track transition"
                  else "작동 중 · ${durationMs} ms 부드러운 트랙 전환"
              },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
        Switch(
          checked = s.crossfadeEnabled,
          onCheckedChange = onToggleCrossfade,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = accent,
              uncheckedThumbColor = Color(0xFFB0B7C3),
              uncheckedTrackColor = Color(0xFF3E424B),
            ),
          modifier = Modifier.testTag("crossfade_menu_enable_switch"),
        )
      }

      // Live Equal-Power Curve Card
      CrossfadeCurveCard(
        durationMs = durationMs,
        crossfadeEnabled = s.crossfadeEnabled,
        crossfadeStatus = state.crossfadeStatus,
        accent = accent,
        isEn = isEn,
      )

      // Slider + Fine Millisecond Steppers Card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          Column {
            Text(
              text = if (isEn) "TRANSITION DURATION" else "전환 지속 시간",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
              fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = "$durationMs ms",
              style = MaterialTheme.typography.headlineMedium,
              fontWeight = FontWeight.Bold,
              color = TextPrimary,
              modifier = Modifier.testTag("crossfade_menu_duration_readout"),
            )
          }
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(0.8.dp, accent.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text = String.format(Locale.US, "%.3f s", durationMs / 1000f),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
          }
        }

        Slider(
          value = durationMs.toFloat(),
          onValueChange = { raw ->
            val clamped = CrossfadeMath.clampDurationMs(raw.roundToInt())
            if (clamped != durationMs) {
              onCrossfadeDurationMsChange(clamped)
            }
          },
          valueRange = CrossfadeMath.MIN_DURATION_MS.toFloat()..CrossfadeMath.MAX_DURATION_MS.toFloat(),
          colors =
            SliderDefaults.colors(
              thumbColor = Color.White,
              activeTrackColor = accent,
              inactiveTrackColor = Color.White.copy(alpha = 0.18f),
            ),
          modifier = Modifier.fillMaxWidth().testTag("crossfade_menu_ms_slider"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${CrossfadeMath.MIN_DURATION_MS} ms",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Text(
            text = if (isEn) "Fine-tune (ms)" else "정밀 미세 조정 (ms)",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Text(
            text = "${CrossfadeMath.MAX_DURATION_MS} ms",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(-100, -10, -1, 1, 10, 100).forEach { delta ->
            val label = if (delta > 0) "+$delta" else "$delta"
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(Color.White.copy(alpha = 0.08f))
                  .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                  .clickable {
                    onCrossfadeDurationMsChange(CrossfadeMath.clampDurationMs(durationMs + delta))
                  }
                  .testTag("crossfade_step_$delta"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }

      // Exact Millisecond Input Card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = if (isEn) "Exact Millisecond Input" else "정확한 밀리초(ms) 직접 입력",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
        )
        Text(
          text =
            if (isEn) "Enter any integer value between ${CrossfadeMath.MIN_DURATION_MS} and ${CrossfadeMath.MAX_DURATION_MS} ms."
            else "${CrossfadeMath.MIN_DURATION_MS} ~ ${CrossfadeMath.MAX_DURATION_MS} ms 사이의 정수 값을 직접 입력하세요.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = exactInputText,
            onValueChange = { raw ->
              val digitsOnly = raw.filter { it.isDigit() }.take(5)
              exactInputText = digitsOnly
            },
            label = { Text(if (isEn) "Duration (ms)" else "전환 시간 (ms)") },
            suffix = { Text("ms", color = TextSecondary) },
            isError = isInputInvalid,
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
              ),
            keyboardActions = KeyboardActions(onDone = { applyExactInput() }),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                focusedLabelColor = accent,
                unfocusedLabelColor = TextSecondary,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = accent,
              ),
            modifier = Modifier.weight(1f).testTag("crossfade_exact_ms_input"),
          )

          Button(
            onClick = { applyExactInput() },
            enabled = parsedInputMs != null,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = Color.White,
                disabledContainerColor = Color.White.copy(alpha = 0.12f),
                disabledContentColor = TextSecondary,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.heightIn(min = 52.dp).testTag("crossfade_apply_ms_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (isEn) "Apply" else "적용",
              fontWeight = FontWeight.Bold,
            )
          }
        }

        if (isInputInvalid) {
          Text(
            text =
              if (isEn) "Please enter a duration between ${CrossfadeMath.MIN_DURATION_MS} and ${CrossfadeMath.MAX_DURATION_MS} ms."
              else "${CrossfadeMath.MIN_DURATION_MS}에서 ${CrossfadeMath.MAX_DURATION_MS} ms 사이의 값을 입력해 주세요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("crossfade_input_error"),
          )
        }
      }

      // Quick Millisecond Presets Card
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.9.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = if (isEn) "Millisecond Presets" else "밀리초 프리셋",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
        )

        val presets = listOf(500, 1500, 3000, 4000, 6500, 10000)
        presets.chunked(3).forEach { rowPresets ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowPresets.forEach { presetMs ->
              val selected = durationMs == presetMs
              val bgColor by animateColorAsState(
                targetValue = if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                label = "preset_bg_$presetMs",
              )
              val borderColor by animateColorAsState(
                targetValue = if (selected) accent else Color.White.copy(alpha = 0.14f),
                label = "preset_border_$presetMs",
              )
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                    .clickable { onCrossfadeDurationMsChange(presetMs) }
                    .testTag("crossfade_menu_preset_${presetMs}ms"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "$presetMs ms",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) Color.White else TextSecondary,
                )
              }
            }
          }
        }
      }

      // Engine Behavior Note
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Icon(
          imageVector = Icons.Rounded.Info,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text =
            if (isEn) {
              "Media3 ExoPlayer fades tracks using an equal-power cosine/sine curve for ${durationMs} ms. Tracks shorter than 2,000 ms skip crossfading, and short tracks cap overlap at 42% of track length."
            } else {
              "Media3 ExoPlayer가 등전력 코사인/사인 곡선으로 ${durationMs} ms 동안 두 트랙을 겹쳐 전환합니다. 2,000 ms 미만 곡은 페이드를 건너뛰며, 짧은 곡은 최대 42% 길이로 자동 제한됩니다."
            },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

      Spacer(Modifier.height(20.dp))
    }
  }
}

@Composable
private fun CrossfadeCurveCard(
  durationMs: Int,
  crossfadeEnabled: Boolean,
  crossfadeStatus: CrossfadeStatus,
  accent: Color,
  isEn: Boolean,
) {
  val incomingColor = Color(0xFF4ADE80)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(SquircleShapeLarge)
        .background(Color.White.copy(alpha = 0.08f))
        .border(0.9.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (isEn) "Equal-Power Curve Preview" else "등전력 페이드 곡선 미리보기",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
      )
      Text(
        text =
          if (crossfadeStatus.isCrossfading) {
            if (isEn) "LIVE ${(crossfadeStatus.progress * 100).roundToInt()}%"
            else "전환 중 ${(crossfadeStatus.progress * 100).roundToInt()}%"
          } else {
            if (crossfadeEnabled) "$durationMs ms" else if (isEn) "Bypassed ($durationMs ms)" else "대기 중 ($durationMs ms)"
          },
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = if (crossfadeStatus.isCrossfading || crossfadeEnabled) accent else TextSecondary,
      )
    }

    Canvas(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(104.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(Color.Black.copy(alpha = 0.22f))
          .padding(12.dp),
    ) {
      val w = size.width
      val h = size.height
      if (w <= 0f || h <= 0f) return@Canvas

      // Midline & reference grid
      drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(0f, h / 2f),
        end = Offset(w, h / 2f),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
      )
      drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(w / 2f, 0f),
        end = Offset(w / 2f, h),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
      )

      val steps = 48
      val outPath = Path()
      val inPath = Path()
      for (i in 0..steps) {
        val t = i.toFloat() / steps.toFloat()
        val x = w * t
        val outY = h * (1f - CrossfadeMath.outgoingGain(t))
        val inY = h * (1f - CrossfadeMath.incomingGain(t))
        if (i == 0) {
          outPath.moveTo(x, outY)
          inPath.moveTo(x, inY)
        } else {
          outPath.lineTo(x, outY)
          inPath.lineTo(x, inY)
        }
      }

      val alphaScale = if (crossfadeEnabled) 1f else 0.45f
      drawPath(
        path = outPath,
        color = accent.copy(alpha = 0.92f * alphaScale),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
      drawPath(
        path = inPath,
        color = incomingColor.copy(alpha = 0.92f * alphaScale),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
      )

      // Equal-power intersection point (-3 dB at t = 0.5)
      val crossY = h * (1f - CrossfadeMath.outgoingGain(0.5f))
      drawCircle(
        color = Color.White.copy(alpha = alphaScale),
        radius = 4.dp.toPx(),
        center = Offset(w * 0.5f, crossY),
      )

      // Live transition playhead when active
      if (crossfadeStatus.isCrossfading) {
        val liveX = w * crossfadeStatus.progress.coerceIn(0f, 1f)
        drawLine(
          color = Color.White,
          start = Offset(liveX, 0f),
          end = Offset(liveX, h),
          strokeWidth = 2.dp.toPx(),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
        Text(
          text = if (isEn) "Outgoing track" else "이전 곡 페이드 아웃",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(incomingColor))
        Text(
          text = if (isEn) "Incoming track" else "다음 곡 페이드 인",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
    }
  }
}
