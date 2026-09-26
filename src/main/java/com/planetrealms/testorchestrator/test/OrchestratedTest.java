package com.planetrealms.testorchestrator.test;

import org.jetbrains.annotations.NotNull;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OrchestratedTest {
    @NotNull String id();
    // FIXME move away from this system, I don't like it because I need to know what the last priority was.
    int priority() default 0;
    boolean enabled() default true;
}