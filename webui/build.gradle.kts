plugins {
    id("notepad.android.library")
}

android {
    namespace = "com.deepanjanxyz.notepad.webui"
}

// The browser workspace is plain HTML, CSS and JavaScript now, so there is nothing to
// compile here: the files in src/main/assets/webui are packaged as they are.
