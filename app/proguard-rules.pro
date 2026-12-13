# Room generated implementations are looked up reflectively.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keepclassmembers class * { @androidx.room.* <methods>; }

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Kotlin coroutines debug metadata
-dontwarn kotlinx.coroutines.**

# 네이버 지도 SDK 는 자체 consumer ProGuard 규칙(NativeApi 등)을 함께 제공한다.
# 그래도 네이티브(JNI)에서 이름으로 부르는 클래스가 있어 SDK 전체를 남긴다.
-keep class com.naver.maps.** { *; }
-dontwarn com.naver.maps.**
