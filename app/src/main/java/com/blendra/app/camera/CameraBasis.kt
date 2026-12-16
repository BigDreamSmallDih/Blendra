package com.blendra.app.camera

import com.blendra.app.transform.Vec3

/** Orthonormal camera axes in world space: [right], [up] and the viewing direction [forward]. */
data class CameraBasis(val right: Vec3, val up: Vec3, val forward: Vec3)
