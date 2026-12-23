import extension.setupDependencyInjection
import extension.testCommonDependencies

/*
 * Copyright (c) 2026 SENS
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 * Please see LICENSE files in the repository root for full details.
 */
plugins {
    id("io.element.android-compose-library")
}

android {
    namespace = "eu.cusens.chat.impl"
}

setupDependencyInjection(generateNodeFactories = false)

dependencies {
    api(projects.sens.api)
    implementation(projects.features.enterprise.api)
    implementation(projects.features.enterprise.implFoss)
    implementation(projects.libraries.compound)
    implementation(projects.libraries.di)
    implementation(projects.libraries.matrix.api)

    testCommonDependencies(libs)
    testImplementation(projects.libraries.androidutils)
    testImplementation(projects.libraries.matrix.test)
    testImplementation(libs.serialization.json)
}
