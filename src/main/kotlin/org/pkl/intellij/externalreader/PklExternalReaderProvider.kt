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
package org.pkl.intellij.externalreader

import com.intellij.openapi.extensions.ExtensionPointName
import com.intellij.openapi.project.Project
import org.pkl.messaging.externalreader.ExternalModuleResolver
import org.pkl.messaging.externalreader.ModuleReaderSpec

/**
 * Lets other plugins contribute module readers for a URI scheme, without an external process.
 *
 * Register an implementation with the `org.pkl.intellij.externalReaderProvider` extension point.
 *
 * Provided readers are only used for resolving modules in the IDE (navigation, completion,
 * highlighting); the Pkl evaluator doesn't know about them. They have the lowest precedence: a
 * reader that's configured in the IDE settings or declared by a `PklProject` for the same scheme
 * wins. If several providers claim the same scheme, the first one (in extension order) wins.
 *
 * Whatever a provider returns is copied into a cache directory so that it can be treated as a file.
 * Call [org.pkl.intellij.externalreader.PklExternalReaderService.invalidateProvidedReaders] when
 * what a provider serves has changed.
 *
 * Threading: [schemes] is called often, including inside read actions, so it must be fast and must
 * not block. [create], and the [Registration]'s resolver, are called on background threads and may
 * block.
 */
interface PklExternalReaderProvider {
  companion object {
    @JvmField
    val EP_NAME: ExtensionPointName<PklExternalReaderProvider> =
      ExtensionPointName.create("org.pkl.intellij.externalReaderProvider")
  }

  /** The schemes this provider serves for [project]. */
  fun schemes(project: Project): Set<String>

  /**
   * Creates the reader for [scheme], which is one of [schemes]. Returns `null` if it's not
   * available (the scheme is then treated as unsupported).
   *
   * Called lazily, and again after [PklExternalReaderService.invalidateProvidedReaders].
   */
  fun create(project: Project, scheme: String): Registration?

  /**
   * What a provider serves for a scheme.
   *
   * @property spec Describes the scheme (e.g. whether its URIs are hierarchical or globbable).
   * @property resolver Reads and lists modules. It's called concurrently from multiple threads, and
   *   it signals a module that can't be read or listed with an [java.io.IOException].
   */
  class Registration(val spec: ModuleReaderSpec, val resolver: ExternalModuleResolver)
}
