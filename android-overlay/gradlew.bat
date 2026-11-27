@rem Gradle startup script for Windows
@if "%DEBUG%"=="" @echo off
@setlocal
set DIRNAME=%~dp0
set APP_BASE_NAME=%~n0
set DEFAULT_JVM_OPTS="-Xmx2048m" "-Dfile.encoding=UTF-8"
java %DEFAULT_JVM_OPTS% -classpath "%DIRNAME%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
endlocal