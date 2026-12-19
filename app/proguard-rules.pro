-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class app.handset.store.data.model.** { *; }
-keep,includedescriptorclasses class app.handset.store.data.repo.QuizInput { *; }
-keep,includedescriptorclasses class app.handset.store.data.repo.ReceiptResult { *; }
-keep,includedescriptorclasses class app.handset.store.data.repo.DiagnosisRule { *; }
-keep,includedescriptorclasses class app.handset.store.ui.LocalBackupPayload { *; }
-keep,includedescriptorclasses class app.handset.store.ui.HandsetViewModel$ObtainiumEntry { *; }
-keep,includedescriptorclasses class app.handset.store.ui.HandsetViewModel$ObtainiumExport { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlinx.serialization.**
