package com.local.lokascan.ui

internal data class LicenseEntry(
    val name: String,
    val artifacts: String,
    val licenseType: String,
    val text: String,
)

internal val APP_LICENSES: List<LicenseEntry> = listOf(
    LicenseEntry(
        name = "LokaScan",
        artifacts = "github.com/zerabyte88/LokaScan",
        licenseType = "MIT License",
        text = """
LokaScan
Copyright (c) 2026 zerabyte88

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
        """.trimIndent(),
    ),
    LicenseEntry(
        name = "Jetpack Compose",
        artifacts = "androidx.compose:compose-bom (ui, ui-graphics, material3, material-icons-extended)",
        licenseType = "Apache License 2.0",
        text = apache2Notice(
            library = "Jetpack Compose",
            copyright = "Copyright (C) 2018-2026 The Android Open Source Project",
        ),
    ),
    LicenseEntry(
        name = "AndroidX Activity",
        artifacts = "androidx.activity:activity-compose",
        licenseType = "Apache License 2.0",
        text = apache2Notice(
            library = "AndroidX Activity",
            copyright = "Copyright (C) 2018-2026 The Android Open Source Project",
        ),
    ),
    LicenseEntry(
        name = "AndroidX Core KTX",
        artifacts = "androidx.core:core-ktx",
        licenseType = "Apache License 2.0",
        text = apache2Notice(
            library = "AndroidX Core KTX",
            copyright = "Copyright (C) 2018-2026 The Android Open Source Project",
        ),
    ),
    LicenseEntry(
        name = "AndroidX Lifecycle",
        artifacts = "androidx.lifecycle:lifecycle-viewmodel-compose",
        licenseType = "Apache License 2.0",
        text = apache2Notice(
            library = "AndroidX Lifecycle",
            copyright = "Copyright (C) 2017-2026 The Android Open Source Project",
        ),
    ),
    LicenseEntry(
        name = "Kotlin & Coroutines",
        artifacts = "org.jetbrains.kotlin, org.jetbrains.kotlinx:kotlinx-coroutines-android",
        licenseType = "Apache License 2.0",
        text = apache2Notice(
            library = "Kotlin Standard Library & kotlinx.coroutines",
            copyright = "Copyright 2000-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.",
        ),
    ),
    LicenseEntry(
        name = "Google ML Kit Document Scanner",
        artifacts = "com.google.android.gms:play-services-mlkit-document-scanner",
        licenseType = "Android SDK License",
        text = googleMlKitNotice(
            library = "Google ML Kit Document Scanner",
            artifact = "com.google.android.gms:play-services-mlkit-document-scanner",
        ),
    ),
    LicenseEntry(
        name = "Google ML Kit Text Recognition",
        artifacts = "com.google.mlkit:text-recognition",
        licenseType = "Android SDK License",
        text = googleMlKitNotice(
            library = "Google ML Kit Text Recognition",
            artifact = "com.google.mlkit:text-recognition",
        ),
    ),
    LicenseEntry(
        name = "PdfBox-Android",
        artifacts = "com.tom-roush:pdfbox-android",
        licenseType = "Apache License 2.0",
        text = apache2Notice(
            library = "PdfBox-Android",
            copyright = "Copyright 2014-2026 Tom Roush and The Apache Software Foundation",
        ),
    ),
)

private fun apache2Notice(library: String, copyright: String): String = """
$library
$copyright

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.

$APACHE_2_TERMS
""".trimIndent()

private fun googleMlKitNotice(library: String, artifact: String): String = """
$library ($artifact)
Copyright Google LLC. All rights reserved.

This component is provided by Google LLC as part of Google Play services and ML Kit for Android.
Use of this library is governed by the Android Software Development Kit License Agreement and the Google APIs Terms of Service:

    https://developer.android.com/studio/terms
    https://developers.google.com/terms
    https://developers.google.com/ml-kit/terms

Unless required by applicable law or agreed to in writing, software distributed under these terms is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
""".trimIndent()

private const val APACHE_2_TERMS = """                                 Apache License
                           Version 2.0, January 2004
                        http://www.apache.org/licenses/

   TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION

   1. Definitions.

      "License" shall mean the terms and conditions for use, reproduction,
      and distribution as defined by Sections 1 through 9 of this document.

      "Licensor" shall mean the copyright owner or entity authorized by
      the copyright owner that is granting the License.

      "Legal Entity" shall mean the union of the acting entity and all
      other entities that control, are controlled by, or are under common
      control with that entity. For the purposes of this definition,
      "control" means (i) the power, direct or indirect, to cause the
      direction or management of such entity, whether by contract or
      otherwise, or (ii) ownership of fifty percent (50%) or more of the
      outstanding shares, or (iii) beneficial ownership of such entity.

      "You" (or "Your") shall mean an individual or Legal Entity
      exercising permissions granted by this License.

      "Source" form shall mean the preferred form for making modifications,
      including but not limited to software source code, documentation
      source, and configuration files.

      "Object" form shall mean any form resulting from mechanical
      transformation or translation of a Source form, including but
      not limited to compiled object code, generated documentation,
      and conversions to other media types.

      "Work" shall mean the work of authorship, whether in Source or
      Object form, made available under the License, as indicated by a
      copyright notice that is included in or attached to the work.

      "Derivative Works" shall mean any work, whether in Source or Object
      form, that is based on (or derived from) the Work and for which the
      editorial revisions, annotations, elaborations, or other modifications
      represent, as a whole, an original work of authorship. For the purposes
      of this License, Derivative Works shall not include works that remain
      separable from, or merely link (or bind by name) to the interfaces of,
      the Work and Derivative Works thereof.

      "Contribution" shall mean any work of authorship, including
      the original version of the Work and any modifications or additions
      to that Work or Derivative Works thereof, that is intentionally
      submitted to Licensor for inclusion in the Work by the copyright owner
      or by an individual or Legal Entity authorized to submit on behalf of
      the copyright owner.

      "Contributor" shall mean Licensor and any individual or Legal Entity
      on behalf of whom a Contribution has been received by Licensor and
      subsequently incorporated within the Work.

   2. Grant of Copyright License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      copyright license to reproduce, prepare Derivative Works of,
      publicly display, publicly perform, sublicense, and distribute the
      Work and such Derivative Works in Source or Object form.

   3. Grant of Patent License. Subject to the terms and conditions of
      this License, each Contributor hereby grants to You a perpetual,
      worldwide, non-exclusive, no-charge, royalty-free, irrevocable
      (except as stated in this section) patent license to make, have made,
      use, offer to sell, sell, import, and otherwise transfer the Work,
      where such license applies only to those patent claims licensable
      by such Contributor that are necessarily infringed by their
      Contribution(s) alone or by combination of their Contribution(s)
      with the Work to which such Contribution(s) was submitted. If You
      institute patent litigation against any entity (including a
      cross-claim or counterclaim in a lawsuit) alleging that the Work
      or a Contribution incorporated within the Work constitutes direct
      or contributory patent infringement, then any patent licenses
      granted to You under this License for that Work shall terminate
      as of the date such litigation is filed.

   4. Redistribution. You may reproduce and distribute copies of the
      Work or Derivative Works thereof in any medium, with or without
      modifications, and in Source or Object form, provided that You
      meet the following conditions:

      (a) You must give any other recipients of the Work or
          Derivative Works a copy of this License; and

      (b) You must cause any modified files to carry prominent notices
          stating that You changed the files; and

      (c) You must retain, in the Source form of any Derivative Works
          that You distribute, all copyright, patent, trademark, and
          attribution notices from the Source form of the Work,
          excluding those notices that do not pertain to any part of
          the Derivative Works; and

      (d) If the Work includes a "NOTICE" text file as part of its
          distribution, then any Derivative Works that You distribute must
          include a readable copy of the attribution notices contained
          within such NOTICE file, excluding those notices that do not
          pertain to any part of the Derivative Works, in at least one
          of the following places: within a NOTICE text file distributed
          as part of the Derivative Works; within the Source form or
          documentation, if provided along with the Derivative Works; or,
          within a display generated by the Derivative Works, if and
          wherever such third-party notices normally appear.

   5. Submission of Contributions. Unless You explicitly state otherwise,
      any Contribution intentionally submitted for inclusion in the Work
      by You to the Licensor shall be under the terms and conditions of
      this License, without any additional terms or conditions.

   6. Trademarks. This License does not grant permission to use the trade
      names, trademarks, service marks, or product names of the Licensor,
      except as required for reasonable and customary use in describing the
      origin of the Work and reproducing the content of the NOTICE file.

   7. Disclaimer of Warranty. Unless required by applicable law or
      agreed to in writing, Licensor provides the Work (and each
      Contributor provides its Contributions) on an "AS IS" BASIS,
      WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
      implied, including, without limitation, any warranties or conditions
      of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
      PARTICULAR PURPOSE. You are solely responsible for determining the
      appropriateness of using or redistributing the Work and assume any
      risks associated with Your exercise of permissions under this License.

   8. Limitation of Liability. In no event and under no legal theory,
      whether in tort (including negligence), contract, or otherwise,
      unless required by applicable law (such as deliberate and grossly
      negligent acts) or agreed to in writing, shall any Contributor be
      liable to You for damages, including any direct, indirect, special,
      incidental, or consequential damages of any character arising as a
      result of this License or out of the use or inability to use the
      Work.

   9. Accepting Warranty or Additional Liability. While redistributing
      the Work or Derivative Works thereof, You may choose to offer,
      and charge a fee for, acceptance of support, warranty, indemnity,
      or other liability obligations and/or rights consistent with this
      License.

   END OF TERMS AND CONDITIONS"""
