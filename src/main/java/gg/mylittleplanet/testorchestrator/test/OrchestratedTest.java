package gg.mylittleplanet.testorchestrator.test;

import org.jetbrains.annotations.NotNull;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OrchestratedTest {
    @NotNull String id();
    int priority() default 0;
    boolean enabled() default true;
}