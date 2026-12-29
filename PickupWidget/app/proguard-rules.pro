# 自用调试包未开启混淆；如需发布再启用 R8 并归档 mapping.txt。
# 保持 Widget Provider 与 Receiver 的组件名，避免 PendingIntent 隐式匹配失效。
-keep class com.example.pickupwidget.widget.** { *; }
-keep class com.example.pickupwidget.system.SmsReceiver { *; }
