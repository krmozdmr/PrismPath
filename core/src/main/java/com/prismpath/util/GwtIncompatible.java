package com.prismpath.util;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Markiert Code, den die Web-Version (GWT) nicht übersetzt, weil er
 * {@code java.io} oder den Klassenpfad braucht. GWT erkennt die Annotation am
 * Namen und lässt den Code weg.
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
public @interface GwtIncompatible {
}
