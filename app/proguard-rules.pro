# Room 生成的实现类通过反射/泛型访问实体，保留必要信息
-keep class com.yue.health.core.db.** { *; }

# PDFBox-Android：内部用 Apache Commons Logging / FontBox，缺失类只报警告
-dontwarn org.apache.commons.logging.**
-dontwarn org.apache.fontbox.**
-dontwarn org.apache.pdfbox.**
# JPXFilter 引用的 JPEG2000 解码器为可选依赖（普通体检报告用不到）
-dontwarn com.gemalto.jp2.**
-keep class org.apache.pdfbox.io.** { *; }
