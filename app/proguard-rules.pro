# ==============================================================================
# CozyDesk Release R8 / ProGuard Rules (Phase 5 - v1.0.0-beta)
# ==============================================================================

# 保留行号与源文件信息，便于排查线上崩溃堆栈
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# ------------------------------------------------------------------------------
# 1. Kotlinx Serialization (网易云 JSON 解析与 Cookie 序列化)
# ------------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.cozydesk.app.**$$serializer { *; }
-keepclassmembers class com.cozydesk.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.cozydesk.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# ------------------------------------------------------------------------------
# 2. Netease DTOs & Phase 6 Backup / Insights Serialization DTOs
# ------------------------------------------------------------------------------
-keep class com.cozydesk.app.data.remote.netease.** { *; }
-keep class com.cozydesk.app.domain.model.** { *; }
-keep class com.cozydesk.app.domain.model.BackupPayload { *; }
-keep class com.cozydesk.app.domain.model.BackupPayload$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupPayload$$serializer { *; }
-keep class com.cozydesk.app.domain.model.BackupTask { *; }
-keep class com.cozydesk.app.domain.model.BackupTask$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupTask$$serializer { *; }
-keep class com.cozydesk.app.domain.model.BackupFocusSession { *; }
-keep class com.cozydesk.app.domain.model.BackupFocusSession$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupFocusSession$$serializer { *; }
-keep class com.cozydesk.app.domain.model.BackupPreferences { *; }
-keep class com.cozydesk.app.domain.model.BackupPreferences$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupPreferences$$serializer { *; }
-keep class com.cozydesk.app.domain.model.DailyCheckIn { *; }
-keep class com.cozydesk.app.domain.model.DailyCheckIn$Companion { *; }
-keep class com.cozydesk.app.domain.model.DailyCheckIn$$serializer { *; }
-keep class com.cozydesk.app.domain.model.CheckInMood { *; }
-keep class com.cozydesk.app.domain.model.CheckInMood$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupRestoreMode { *; }
-keep class com.cozydesk.app.domain.model.BackupRestoreMode$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupRestoreResult { *; }
-keep class com.cozydesk.app.domain.model.BackupRestoreResult$Companion { *; }
-keep class com.cozydesk.app.domain.model.BackupRestoreResult$$serializer { *; }
-keep class com.cozydesk.app.domain.model.DiagnosticsReport { *; }
-keep class com.cozydesk.app.domain.model.DiagnosticsReport$Companion { *; }
-keep class com.cozydesk.app.domain.model.DiagnosticsReport$$serializer { *; }
-keepclassmembers enum com.cozydesk.app.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ------------------------------------------------------------------------------
# 3. AndroidX Room (实体、DAO 与数据库实现类，含 Room v3 DailyCheckIn)
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.cozydesk.app.data.local.entity.DailyCheckInEntity { *; }
-keep interface com.cozydesk.app.data.local.dao.DailyCheckInDao { *; }
-keep class com.cozydesk.app.data.local.entity.QuickNoteEntity { *; }
-keep interface com.cozydesk.app.data.local.dao.QuickNoteDao { *; }
-keep class com.cozydesk.app.data.local.entity.CountdownEventEntity { *; }
-keep interface com.cozydesk.app.data.local.dao.CountdownEventDao { *; }
-keep class com.cozydesk.app.data.local.CozyDeskDatabase_Impl { *; }
-keep class com.cozydesk.app.data.local.dao.*_Impl { *; }
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------------------
# 4. OkHttp & Okio (直连网易云网络栈)
# ------------------------------------------------------------------------------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# ------------------------------------------------------------------------------
# 5. AndroidX Media3 (ExoPlayer & MediaSessionService)
# ------------------------------------------------------------------------------
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.common.** { *; }
-keep class com.cozydesk.app.core.audio.MusicPlaybackService { *; }
-keep class com.cozydesk.app.core.audio.WhiteNoiseForegroundService { *; }
-keep class com.cozydesk.app.core.timer.PomodoroForegroundService { *; }

# ------------------------------------------------------------------------------
# 6. Coil & ZXing (本地封面加载与二维码离线渲染)
# ------------------------------------------------------------------------------
-dontwarn coil.**
-dontwarn com.google.zxing.**

# ------------------------------------------------------------------------------
# 7. AndroidX DataStore Preferences & Coroutines
# ------------------------------------------------------------------------------
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn kotlinx.coroutines.debug.**
