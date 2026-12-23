-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.forkix.app.data.model.** { *; }
-keep,includedescriptorclasses class com.forkix.app.data.repo.QuizInput { *; }
-keep,includedescriptorclasses class com.forkix.app.data.repo.ReceiptResult { *; }
-keep,includedescriptorclasses class com.forkix.app.data.repo.DiagnosisRule { *; }
-keep,includedescriptorclasses class com.forkix.app.ui.LocalBackupPayload { *; }
-keep,includedescriptorclasses class com.forkix.app.ui.ForkixViewModel$ObtainiumEntry { *; }
-keep,includedescriptorclasses class com.forkix.app.ui.ForkixViewModel$ObtainiumExport { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlinx.serialization.**
