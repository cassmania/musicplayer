package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqPresetModel
import com.example.model.ReverbPreset
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun EqProfileActionBar(
  userProfileCount: Int,
  activeUserPreset: EqPresetModel?,
  accentColor: Color,
  glassSurface: Color,
  glassBorder: Color,
  isEn: Boolean,
  onSaveNewClick: () -> Unit,
  onOverwriteActiveClick: (EqPresetModel) -> Unit,
  onManageClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier =
        Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .clip(SquircleShapeMedium)
          .background(accentColor.copy(alpha = 0.18f))
          .border(0.8.dp, accentColor.copy(alpha = 0.48f), SquircleShapeMedium)
          .clickable(onClick = onSaveNewClick)
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("eq_save_profile_button"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.BookmarkAdd,
        contentDescription = if (isEn) "Save current EQ profile" else "현재 EQ 프로필 저장",
        tint = accentColor,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = if (isEn) "Save Profile" else "프로필 저장",
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (activeUserPreset != null) {
      Row(
        modifier =
          Modifier
            .heightIn(min = 48.dp)
            .clip(SquircleShapeMedium)
            .background(glassSurface)
            .border(0.8.dp, glassBorder, SquircleShapeMedium)
            .clickable { onOverwriteActiveClick(activeUserPreset) }
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("eq_overwrite_active_button"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.Sync,
          contentDescription = if (isEn) "Update active profile" else "선택 프로필 업데이트",
          tint = accentColor,
          modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = if (isEn) "Update" else "덮어쓰기",
          style = MaterialTheme.typography.labelLarge,
          color = TextPrimary,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
        )
      }
    }

    Row(
      modifier =
        Modifier
          .weight(1f)
          .heightIn(min = 48.dp)
          .clip(SquircleShapeMedium)
          .background(glassSurface)
          .border(0.8.dp, glassBorder, SquircleShapeMedium)
          .clickable(onClick = onManageClick)
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("eq_manage_profiles_button"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.Bookmarks,
        contentDescription = if (isEn) "Open EQ preset manager" else "EQ 프로필 관리자 열기",
        tint = TextPrimary,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = if (isEn) "Profiles ($userProfileCount)" else "프로필 ($userProfileCount)",
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqPresetManagerSheet(
  userPresets: List<EqPresetModel>,
  builtinPresets: List<EqPresetModel>,
  activePresetId: String,
  accentColor: Color,
  glassSurface: Color,
  glassBorder: Color,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onApplyPreset: (EqPresetModel) -> Unit,
  onRequestCreateNew: () -> Unit,
  onOverwriteUserPreset: (EqPresetModel) -> Unit,
  onRequestRename: (EqPresetModel) -> Unit,
  onDeleteUserPreset: (EqPresetModel) -> Unit,
  onRequestDuplicateBuiltin: (EqPresetModel) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = Color(0xFF151923),
    contentColor = TextPrimary,
    modifier = Modifier.testTag("eq_preset_manager_sheet"),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 18.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (isEn) "EQ Profile Manager" else "EQ 프로필 관리자",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
          )
          Text(
            text =
              if (isEn) "Room database local sound profiles"
              else "Room 데이터베이스에 저장된 사용자 EQ 프로필",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = onRequestCreateNew,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = accentColor,
              contentColor = Color.White,
            ),
          shape = CircleShape,
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("eq_manager_save_new_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = if (isEn) "Save Current" else "새로 저장",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Spacer(Modifier.height(14.dp))

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 22.dp),
      ) {
        item(key = "header_user") {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isEn) "MY PROFILES (${userPresets.size})" else "내 EQ 프로필 (${userPresets.size})",
              style = MaterialTheme.typography.labelMedium,
              color = accentColor,
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.8.sp,
            )
          }
        }

        if (userPresets.isEmpty()) {
          item(key = "empty_user") {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(SquircleShapeLarge)
                  .background(glassSurface)
                  .border(0.8.dp, glassBorder, SquircleShapeLarge)
                  .padding(horizontal = 18.dp, vertical = 20.dp)
                  .testTag("eq_manager_empty_state"),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(30.dp),
              )
              Spacer(Modifier.height(8.dp))
              Text(
                text =
                  if (isEn) "No custom EQ profiles saved yet"
                  else "저장된 사용자 EQ 프로필이 없습니다",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text =
                  if (isEn) "Dial in your sliders or clone a studio template below to persist it locally."
                  else "밴드와 공간감 설정을 조정한 뒤 '새로 저장'을 눌러 나만의 사운드를 보관하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
          }
        } else {
          items(userPresets, key = { it.id }) { preset ->
            UserEqProfileCard(
              preset = preset,
              isSelected = preset.id == activePresetId,
              accentColor = accentColor,
              glassSurface = glassSurface,
              glassBorder = glassBorder,
              isEn = isEn,
              onApply = { onApplyPreset(preset) },
              onOverwrite = { onOverwriteUserPreset(preset) },
              onRename = { onRequestRename(preset) },
              onDelete = { onDeleteUserPreset(preset) },
            )
          }
        }

        item(key = "header_templates") {
          Spacer(Modifier.height(6.dp))
          Text(
            text = if (isEn) "CLONE STUDIO TEMPLATES" else "기본 프리셋 복제해서 저장",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
          )
        }

        items(builtinPresets.filterNot { it.id == "custom" }, key = { "tpl_${it.id}" }) { template ->
          TemplateEqRow(
            preset = template,
            isSelected = template.id == activePresetId,
            accentColor = accentColor,
            glassSurface = glassSurface,
            glassBorder = glassBorder,
            isEn = isEn,
            onApply = { onApplyPreset(template) },
            onClone = { onRequestDuplicateBuiltin(template) },
          )
        }
      }
    }
  }
}

@Composable
private fun UserEqProfileCard(
  preset: EqPresetModel,
  isSelected: Boolean,
  accentColor: Color,
  glassSurface: Color,
  glassBorder: Color,
  isEn: Boolean,
  onApply: () -> Unit,
  onOverwrite: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  val bassPct = ((preset.bassBoost / 1000f) * 100f).roundToInt()
  val virtPct = ((preset.virtualizer / 1000f) * 100f).roundToInt()
  val reverbLabel =
    ReverbPreset.entries.firstOrNull { it.index == preset.reverbIndex }?.let {
      if (isEn) it.labelEn else it.labelKo
    } ?: "Off"
  val bandModeLabel = if (preset.is10BandPreferred) (if (isEn) "10-Band" else "10밴드") else (if (isEn) "5-Band" else "5밴드")

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(SquircleShapeLarge)
        .background(if (isSelected) accentColor.copy(alpha = 0.14f) else glassSurface)
        .border(
          width = if (isSelected) 1.1.dp else 0.8.dp,
          color = if (isSelected) accentColor.copy(alpha = 0.72f) else glassBorder,
          shape = SquircleShapeLarge,
        )
        .clickable(onClick = onApply)
        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
        .testTag("eq_user_profile_card_${preset.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      MiniEqCurveSparkline(
        bands10 = preset.bands10,
        accentColor = if (isSelected) accentColor else TextSecondary,
        modifier = Modifier.width(64.dp).height(34.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = if (isEn) preset.nameEn else preset.nameKo,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (isSelected) {
            Row(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(accentColor.copy(alpha = 0.25f))
                  .padding(horizontal = 7.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(11.dp),
              )
              Text(
                text = if (isEn) "ACTIVE" else "적용됨",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = accentColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
        Spacer(Modifier.height(2.dp))
        Text(
          text = "$bandModeLabel · Bass $bassPct% · Virt $virtPct% · $reverbLabel",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onOverwrite,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("eq_profile_update_${preset.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Sync,
            contentDescription = if (isEn) "Update profile with current EQ" else "현재 설정으로 프로필 덮어쓰기",
            tint = accentColor,
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = onRename,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("eq_profile_rename_${preset.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = if (isEn) "Rename EQ profile" else "프로필 이름 변경",
            tint = TextPrimary,
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("eq_profile_delete_${preset.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = if (isEn) "Delete EQ profile" else "프로필 삭제",
            tint = Color(0xFFFF6B6B),
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TemplateEqRow(
  preset: EqPresetModel,
  isSelected: Boolean,
  accentColor: Color,
  glassSurface: Color,
  glassBorder: Color,
  isEn: Boolean,
  onApply: () -> Unit,
  onClone: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .clip(SquircleShapeMedium)
        .background(if (isSelected) accentColor.copy(alpha = 0.12f) else glassSurface.copy(alpha = 0.72f))
        .border(
          width = 0.7.dp,
          color = if (isSelected) accentColor.copy(alpha = 0.5f) else glassBorder,
          shape = SquircleShapeMedium,
        )
        .clickable(onClick = onApply)
        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    MiniEqCurveSparkline(
      bands10 = preset.bands10,
      accentColor = if (isSelected) accentColor else Color(0xFF9AA4B2),
      modifier = Modifier.width(52.dp).height(28.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = if (isEn) preset.nameEn else preset.nameKo,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "Bass ${(preset.bassBoost / 10)}% · Virt ${(preset.virtualizer / 10)}%",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }
    IconButton(
      onClick = onClone,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("eq_clone_preset_${preset.id}"),
    ) {
      Icon(
        imageVector = Icons.Rounded.ContentCopy,
        contentDescription = if (isEn) "Clone to My Profiles" else "내 프로필로 복제",
        tint = accentColor,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun MiniEqCurveSparkline(
  bands10: List<Float>,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(Color.Black.copy(alpha = 0.25f))
        .padding(horizontal = 4.dp, vertical = 4.dp),
  ) {
    val w = size.width
    val h = size.height
    val midY = h / 2f
    drawLine(
      color = Color.White.copy(alpha = 0.14f),
      start = Offset(0f, midY),
      end = Offset(w, midY),
      strokeWidth = 1f,
    )
    val pts =
      bands10.take(10).mapIndexed { idx, db ->
        val x = if (bands10.size <= 1) w / 2f else (idx.toFloat() / 9f) * w
        val norm = ((15f - db.coerceIn(-15f, 15f)) / 30f)
        Offset(x, norm * h)
      }
    if (pts.size >= 2) {
      val path = Path().apply {
        moveTo(pts.first().x, pts.first().y)
        for (i in 1 until pts.size) {
          val p0 = pts[i - 1]
          val p1 = pts[i]
          val cx = (p0.x + p1.x) / 2f
          cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
        }
      }
      val fillPath = Path().apply {
        addPath(path)
        lineTo(pts.last().x, midY)
        lineTo(pts.first().x, midY)
        close()
      }
      drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.35f), accentColor.copy(alpha = 0.04f))),
      )
      drawPath(
        path = path,
        color = accentColor,
        style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}

@Composable
fun SaveEqProfileDialog(
  title: String,
  confirmLabel: String,
  initialName: String,
  accentColor: Color,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var nameText by remember(initialName) { mutableStateOf(initialName) }
  val isValid = nameText.trim().isNotEmpty()

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF1A1E29),
    titleContentColor = TextPrimary,
    textContentColor = TextPrimary,
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text =
            if (isEn) "Stores your current band levels, Bass Boost, Virtualizer, and Reverb in Room."
            else "현재 주파수 밴드 게인, 베이스 부스트, 버추얼라이저, 리버브 설정을 Room DB에 저장합니다.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
        OutlinedTextField(
          value = nameText,
          onValueChange = { if (it.length <= 40) nameText = it },
          singleLine = true,
          label = {
            Text(if (isEn) "Profile Name" else "프로필 이름")
          },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = accentColor,
              unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedLabelColor = accentColor,
              unfocusedLabelColor = TextSecondary,
              cursorColor = accentColor,
            ),
          modifier = Modifier.fillMaxWidth().testTag("eq_profile_name_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { if (isValid) onConfirm(nameText.trim()) },
        enabled = isValid,
        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
        modifier = Modifier.testTag("eq_profile_confirm_button"),
      ) {
        Text(confirmLabel, color = Color.White)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(if (isEn) "Cancel" else "취소", color = TextSecondary)
      }
    },
  )
}
