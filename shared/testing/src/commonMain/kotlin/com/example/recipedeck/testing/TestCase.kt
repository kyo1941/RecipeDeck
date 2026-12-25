package com.example.recipedeck.testing

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.SOURCE)
annotation class TestCase(val situation: Situation)

enum class Situation {
    NORMAL,
    REJECTED,
    UNEXPECTED_FAILURE,
}
