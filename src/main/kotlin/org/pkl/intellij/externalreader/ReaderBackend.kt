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

import java.io.IOException
import org.pkl.messaging.externalreader.ExternalModuleResolver
import org.pkl.messaging.externalreader.ExternalReader
import org.pkl.messaging.externalreader.ExternalReaderProcess
import org.pkl.messaging.externalreader.ModuleReaderSpec

/** Where a [ReaderState] gets its spec and its modules from. */
internal interface ReaderBackend {
  /** Names the backend in the cache directory layout (`<cacheDir>/<id>/<scheme>`). */
  val id: String

  /** Talks to the reader, so don't call this in time-sensitive places. */
  fun spec(scheme: String): ModuleReaderSpec?

  fun resolver(evaluatorId: Long): ExternalModuleResolver
}

/** A reader that's an external process; processes are shared between equal [reader]s. */
internal class ProcessBackend(
  private val reader: ExternalReader,
  private val processes: MutableMap<ExternalReader, ExternalReaderProcess>,
) : ReaderBackend {
  override val id: String = Integer.toHexString(reader.hashCode())

  private val process: ExternalReaderProcess
    get() = processes.computeIfAbsent(reader) { ExternalReaderProcess.of(it) }

  override fun spec(scheme: String): ModuleReaderSpec? = process.getModuleReaderSpec(scheme)

  override fun resolver(evaluatorId: Long): ExternalModuleResolver =
    process.getModuleResolver(evaluatorId)
}

/** A reader that a [PklExternalReaderProvider] serves in-process. */
internal class ProvidedBackend(
  val provider: PklExternalReaderProvider,
  private val create: () -> PklExternalReaderProvider.Registration?,
) : ReaderBackend {
  // Prefixed so that it can't be mistaken for the hash of a process-backed reader.
  override val id: String = "ext-" + Integer.toHexString(provider.javaClass.name.hashCode())

  private val registration: PklExternalReaderProvider.Registration? by lazy(create)

  override fun spec(scheme: String): ModuleReaderSpec? = registration?.spec

  override fun resolver(evaluatorId: Long): ExternalModuleResolver =
    registration?.resolver
      ?: throw IOException(
        "Reader provider ${provider.javaClass.name} has no reader for the scheme"
      )
}
