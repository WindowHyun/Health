package com.windowhyun.health.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.windowhyun.health.core.util.ExerciseGuide

/**
 * 종목의 자세 영상 검색 결과를 연다. 유튜브 앱이 있으면 그쪽으로, 없으면 브라우저로 열린다.
 * 열 앱이 하나도 없으면 이유를 짧게 알린다(예외로 앱이 꺼지지 않게).
 */
fun openExerciseVideo(context: Context, exerciseName: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ExerciseGuide.videoSearchUrl(exerciseName)))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "영상을 열 수 있는 앱이 없습니다.", Toast.LENGTH_SHORT).show()
    }
}
