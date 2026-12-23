# 배포용 빌드 축소 규칙. 이름은 바꾸지 않는다(오류 기록을 그대로 읽을 수 있게).
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*

# Rust(JNI) 다리: 네이티브 쪽이 클래스·메서드 이름으로 찾는다
-keepclasseswithmembers,includedescriptorclasses class * { native <methods>; }
-keep class com.example.rust.** { *; }
-keep class app.instastyle.** { *; }

# 받기 엔진: NewPipe Extractor 와 그 안의 자바스크립트 엔진(Rhino)은 리플렉션으로 클래스를 찾는다
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.** { *; }
-keep class com.grack.nanojson.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn org.mozilla.**
-dontwarn org.jsoup.**
-dontwarn com.google.re2j.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.jspecify.annotations.**

# MP3 변환(jump3r)과 그 짝인 javax.sound 대용 클래스
-keep class de.sciss.jump3r.** { *; }
-keep class javax.sound.sampled.** { *; }
-dontwarn javax.sound.**

# FFmpeg 소리 디코더는 Media3 가 이름으로 불러온다
-keep class androidx.media3.decoder.ffmpeg.** { *; }
