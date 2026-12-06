# Test dependencies carry Error Prone annotations referring to this compile-time
# JDK enum. It is not an Android runtime dependency. Apply only to instrumentation.
-dontwarn javax.lang.model.element.Modifier
