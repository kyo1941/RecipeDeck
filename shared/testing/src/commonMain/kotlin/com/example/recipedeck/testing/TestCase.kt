package com.example.recipedeck.testing

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.SOURCE)
annotation class TestCase(
    val situation: Situation,
    val confirmsStepByStep: Boolean = false,
)

enum class Situation {
    NORMAL,
    REJECTED,
    UNEXPECTED_FAILURE,
}
