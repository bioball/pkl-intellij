/**
 * Copyright © 2026 Apple Inc. and the Pkl project authors. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.pkl.intellij.resolve

import com.intellij.testFramework.PlatformTestUtil
import java.io.IOException
import java.net.URI
import org.assertj.core.api.Assertions.assertThat
import org.pkl.intellij.PklTestCase
import org.pkl.intellij.externalreader.PklExternalReaderProvider
import org.pkl.intellij.externalreader.pklExternalReaderService
import org.pkl.intellij.psi.PklModule
import org.pkl.intellij.psi.PklModuleUriReference
import org.pkl.messaging.PathElement
import org.pkl.messaging.externalreader.ExternalModuleResolver
import org.pkl.messaging.externalreader.ModuleReaderSpec

class ExternalReaderProviderTest : PklTestCase() {
  private class InMemoryProvider(val modules: MutableMap<String, String>) :
    PklExternalReaderProvider {
    override fun schemes(project: com.intellij.openapi.project.Project) = setOf("mem")

    override fun create(project: com.intellij.openapi.project.Project, scheme: String) =
      PklExternalReaderProvider.Registration(
        ModuleReaderSpec("mem", true, true, true),
        object : ExternalModuleResolver {
          override fun resolveModule(uri: URI): String =
            modules[uri.path] ?: throw IOException("no such module: $uri")

          override fun hasElement(elementUri: URI) = elementUri.path in modules

          override fun listElements(baseUri: URI): List<PathElement> =
            modules.keys.map { PathElement(it.substringAfterLast('/'), false) }
        },
      )
  }

  private fun register(provider: PklExternalReaderProvider) {
    PklExternalReaderProvider.EP_NAME.point.registerExtension(provider, testRootDisposable)
  }

  private fun awaitFetched(uri: String) {
    var found = false
    PlatformTestUtil.waitWithEventsDispatching(
      "Timed out waiting for $uri",
      {
        found = project.pklExternalReaderService.resolve(URI(uri), null) != null
        found
      },
      60,
    )
  }

  private fun resolveAtCaret(): PklModule {
    val reference = myFixture.getReferenceAtCaretPosition()
    assertThat(reference).isInstanceOf(PklModuleUriReference::class.java)
    return reference!!.resolve() as PklModule
  }

  fun `test provider - resolves import`() {
    register(InMemoryProvider(mutableMapOf("/a/b.pkl" to "foo = 1")))
    myFixture.configureByText("main.pkl", """import "mem:/a/<caret>b.pkl"""")
    awaitFetched("mem:/a/b.pkl")

    val resolved = resolveAtCaret()
    assertThat(resolved.name).isEqualTo("b.pkl")
    assertThat(project.pklExternalReaderService.originalUri(resolved.virtualFile).toString())
      .isEqualTo("mem:/a/b.pkl")
  }

  fun `test provider - invalidation fetches changed content`() {
    val modules = mutableMapOf("/a/b.pkl" to "foo = 1")
    register(InMemoryProvider(modules))
    myFixture.configureByText("main.pkl", """import "mem:/a/b.pkl"""")
    awaitFetched("mem:/a/b.pkl")
    val service = project.pklExternalReaderService
    assertThat(String(service.resolve(URI("mem:/a/b.pkl"), null)!!.contentsToByteArray()))
      .isEqualTo("foo = 1")

    modules["/a/b.pkl"] = "foo = 2"
    service.invalidateProvidedReaders()
    PlatformTestUtil.waitWithEventsDispatching(
      "Timed out waiting for refetch",
      {
        service.resolve(URI("mem:/a/b.pkl"), null)?.let { String(it.contentsToByteArray()) } ==
          "foo = 2"
      },
      60,
    )
  }
}
