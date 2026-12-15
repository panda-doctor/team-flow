package com.teamflow.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 按 UTF-8 字节数校验文本长度；用于 BCrypt 72 字节密码上限等字符数≠字节数的边界。 */
@Documented
@Constraint(validatedBy = Utf8ByteLengthValidator.class)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER,
        ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Utf8ByteLength {

    int max();

    String message() default "UTF-8 字节长度不能超过 {max}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
