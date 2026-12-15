package com.windowhyun.health.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// 팔레트는 무채색 + 주황 하나다. 주황은 "완료 · 진행 · 주된 행동"에만 쓰고 나머지는 면의 단계(배경 < 카드 < 입력칸)로
// 깊이를 만든다. 색이 여러 가지면 알록달록해 보여 운동 앱답지 않았고, 검정 + 형광 주황은 너무 흔한 조합이었다.
//
// Material 3 의 색 역할은 서로 맞물려 있어 일부만 지정하면 나머지는 라이브러리 기본값(보라)이
// 남는다. 표면 계열까지 끝까지 지정한다.
//  - primary            : 기본 버튼 · 스위치 · 글자 버튼. 두 모드 모두 주황.
//  - primaryContainer   : 강조 면. 주황.
//  - secondaryContainer : 선택된 칩 · 세그먼트. 라이트는 검정, 다크는 흰색(선택 = 대비가 가장 큰 것).
//  - surfaceContainer*  : 카드 · 시트. 배경보다 한 단계씩 밝다(라이트는 흰색 카드, 다크는 한 단계 밝은 회색).

/** 강조색. 어디서나 같은 주황(라이트는 흰 글자 대비 4.5:1 을 위해 더 진하게, 다크는 어두운 글자를 얹는다). */
val HealthAccent = Color(0xFFFF6A2B)
val HealthAccentLight = Color(0xFFC23F08)

// 라이트
val md_light_primary = HealthAccentLight
val md_light_onPrimary = Color(0xFFFFFFFF)
val md_light_primaryContainer = HealthAccentLight
val md_light_onPrimaryContainer = Color(0xFFFFFFFF)
val md_light_secondary = Color(0xFF3F4147)
val md_light_onSecondary = Color(0xFFFFFFFF)
val md_light_secondaryContainer = Color(0xFF141517)
val md_light_onSecondaryContainer = Color(0xFFFFFFFF)
val md_light_tertiary = HealthAccentLight
val md_light_onTertiary = Color(0xFFFFFFFF)
val md_light_tertiaryContainer = HealthAccentLight
val md_light_onTertiaryContainer = Color(0xFFFFFFFF)
val md_light_error = Color(0xFFBA1A1A)
val md_light_onError = Color(0xFFFFFFFF)
val md_light_errorContainer = Color(0xFFFFDAD6)
val md_light_onErrorContainer = Color(0xFF410002)
val md_light_background = Color(0xFFF2F2F0)
val md_light_onBackground = Color(0xFF141517)
val md_light_surface = Color(0xFFF2F2F0)
val md_light_onSurface = Color(0xFF141517)
val md_light_surfaceVariant = Color(0xFFECECE9)
val md_light_onSurfaceVariant = Color(0xFF5A5E66) // 회색 바탕 대비 5:1 이상
val md_light_outline = Color(0xFF8A8D95)
val md_light_outlineVariant = Color(0xFFE0E0DC) // 구분선
val md_light_surfaceDim = Color(0xFFE1E1DD)
val md_light_surfaceBright = Color(0xFFFFFFFF)
val md_light_surfaceContainerLowest = Color(0xFFFFFFFF)
val md_light_surfaceContainerLow = Color(0xFFFFFFFF)
val md_light_surfaceContainer = Color(0xFFFFFFFF)
val md_light_surfaceContainerHigh = Color(0xFFECECE9)
val md_light_surfaceContainerHighest = Color(0xFFE1E1DD)
val md_light_inverseSurface = Color(0xFF141517)
val md_light_inverseOnSurface = Color(0xFFF2F2F0)

// 다크
val md_dark_primary = HealthAccent
val md_dark_onPrimary = Color(0xFF0D0E10)
val md_dark_primaryContainer = HealthAccent
val md_dark_onPrimaryContainer = Color(0xFF0D0E10)
val md_dark_secondary = Color(0xFFD4D4D8)
val md_dark_onSecondary = Color(0xFF0D0E10)
val md_dark_secondaryContainer = Color(0xFFF3F3F4)
val md_dark_onSecondaryContainer = Color(0xFF0D0E10)
val md_dark_tertiary = HealthAccent
val md_dark_onTertiary = Color(0xFF0D0E10)
val md_dark_tertiaryContainer = HealthAccent
val md_dark_onTertiaryContainer = Color(0xFF0D0E10)
val md_dark_error = Color(0xFFFFB4AB)
val md_dark_onError = Color(0xFF690005)
val md_dark_errorContainer = Color(0xFF93000A)
val md_dark_onErrorContainer = Color(0xFFFFDAD6)
val md_dark_background = Color(0xFF0D0E10)
val md_dark_onBackground = Color(0xFFF3F3F4)
val md_dark_surface = Color(0xFF0D0E10)
val md_dark_onSurface = Color(0xFFF3F3F4)
val md_dark_surfaceVariant = Color(0xFF22252B)
val md_dark_onSurfaceVariant = Color(0xFFA6ABB4) // 가장 밝은 카드(#2C3037) 위에서도 4.5:1 이상
val md_dark_outline = Color(0xFF6B7078)
val md_dark_outlineVariant = Color(0xFF24272C) // 구분선
val md_dark_surfaceDim = Color(0xFF0D0E10)
val md_dark_surfaceBright = Color(0xFF2C3037)
val md_dark_surfaceContainerLowest = Color(0xFF090A0B)
val md_dark_surfaceContainerLow = Color(0xFF121316)
val md_dark_surfaceContainer = Color(0xFF17191D)
val md_dark_surfaceContainerHigh = Color(0xFF22252B)
val md_dark_surfaceContainerHighest = Color(0xFF2C3037)
val md_dark_inverseSurface = Color(0xFFF3F3F4)
val md_dark_inverseOnSurface = Color(0xFF0D0E10)
