# Only the libraries get shrunk; our own code is small and uses a little reflection
# (Store.create loads PlayStore by name).
-keep class tw.zhuyin.keyboard.** { *; }
