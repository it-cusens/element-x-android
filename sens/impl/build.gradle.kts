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
    alias(libs.plugins.kotlin.serialization)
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
    implementation(projects.libraries.core)
    implementation(projects.libraries.di)
    implementation(projects.libraries.matrix.api)
    // Element's interfaces hide what we need for the recovery key: the token and the import of a member's secrets.
    implementation(projects.libraries.matrix.impl)
    implementation(projects.libraries.network)
    implementation(libs.matrix.sdk)
    implementation(libs.androidx.corektx)
    implementation(libs.serialization.json)
    implementation(platform(libs.network.okhttp.bom))
    implementation(libs.network.okhttp)

    testCommonDependencies(libs)
    testImplementation(projects.libraries.androidutils)
    testImplementation(projects.libraries.matrix.test)
}
