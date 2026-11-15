package com.mrperfectlyfine.petu.core.integrations.googlehealth

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FUNCTION)
annotation class GoogleHealthClient
