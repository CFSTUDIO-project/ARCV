# Optional dependencies referenced by Apache Commons Compress / Commons IO / Lang that ARCV does not ship.
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-dontwarn org.apache.commons.lang3.**
-dontwarn org.apache.commons.codec.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.osgi.**
-dontwarn javax.annotation.**
-dontwarn java.lang.management.**
-dontwarn java.beans.**
-dontwarn org.objectweb.asm.**

# Keep real class and method names so a crash log from a phone stays readable.
-dontobfuscate
