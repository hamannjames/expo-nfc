package com.hamann.exponfc

import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

class ExpoNfcModule : Module() {
  override fun definition() = ModuleDefinition {
    Name("ExpoNfc")
  }
}
