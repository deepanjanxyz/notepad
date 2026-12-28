plugins {
    id("notepad.android.library")
}

android {
    namespace = "com.deepanjanxyz.notepad.core.ipc"

    buildFeatures {
        aidl = true
    }
}
