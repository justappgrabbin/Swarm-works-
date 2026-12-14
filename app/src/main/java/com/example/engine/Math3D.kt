package com.example.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float) = if (s != 0f) Vec3(x / s, y / s, z / s) else ZERO

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSquared())
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-5f) this / len else Vec3(0f, 1f, 0f)
    }

    fun distanceTo(other: Vec3): Float = (this - other).length()

    fun rotateX(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(x, y * c - z * s, y * s + z * c)
    }

    fun rotateY(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(x * c + z * s, y, -x * s + z * c)
    }

    fun rotateZ(angleRad: Float): Vec3 {
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec3(x * c - y * s, x * s + y * c, z)
    }

    fun rotateEuler(rx: Float, ry: Float, rz: Float): Vec3 {
        return this.rotateX(rx).rotateY(ry).rotateZ(rz)
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
        val PHI: Float = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
    }
}

data class CameraState(
    val yaw: Float = 0.52f,
    val pitch: Float = 0.36f,
    val distance: Float = 7.4f,
    val target: Vec3 = Vec3(0f, 0.7f, 0f),
    val fov: Float = 520f,
    val autoOrbit: Boolean = true
) {
    fun project(
        worldPoint: Vec3,
        viewportWidth: Float,
        viewportHeight: Float
    ): ProjectedPoint? {
        val rel = worldPoint - target
        // World-to-camera rotation
        val cy = cos(-yaw)
        val sy = sin(-yaw)
        val x1 = rel.x * cy + rel.z * sy
        val z1 = -rel.x * sy + rel.z * cy
        val y1 = rel.y

        val cp = cos(-pitch)
        val sp = sin(-pitch)
        val y2 = y1 * cp - z1 * sp
        val z2 = y1 * sp + z1 * cp

        val camZ = z2 + distance
        if (camZ <= 0.35f) return null

        val scale = (minOf(viewportWidth, viewportHeight) * 0.95f) / camZ
        val sx = viewportWidth * 0.5f + x1 * scale
        val syScreen = viewportHeight * 0.5f - y2 * scale
        return ProjectedPoint(
            x = sx,
            y = syScreen,
            depth = camZ,
            scale = scale
        )
    }

    fun cameraPosition(): Vec3 {
        val cp = cos(pitch)
        val sp = sin(pitch)
        val cy = cos(yaw)
        val sy = sin(yaw)
        val dir = Vec3(
            x = -sy * cp,
            y = sp,
            z = -cy * cp
        )
        return target - dir * distance
    }
}

data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val depth: Float,
    val scale: Float
)

fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

fun lerpVec3(a: Vec3, b: Vec3, t: Float): Vec3 = Vec3(
    lerpFloat(a.x, b.x, t),
    lerpFloat(a.y, b.y, t),
    lerpFloat(a.z, b.z, t)
)

fun clampAngle(rad: Float): Float {
    var a = rad
    val twoPi = (2.0 * PI).toFloat()
    while (a > PI.toFloat()) a -= twoPi
    while (a < -PI.toFloat()) a += twoPi
    return a
}
