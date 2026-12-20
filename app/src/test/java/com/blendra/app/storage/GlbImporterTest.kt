package com.blendra.app.storage

import com.blendra.app.mcp.MeshSpec
import com.blendra.app.objects.Primitives
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GlbImporterTest {
    private fun export(kind: ObjectKind, t: Transform = Transform()): ByteArray =
        GlbExporter.export(listOf(ExportItem("o", t, Primitives.baseName(kind), Primitives.mesh(kind))))

    private fun extent(m: MeshSpec, axis: Int): Float {
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        for (i in 0 until m.vertexCount) { val v = m.positions[i * 3 + axis]; lo = minOf(lo, v); hi = maxOf(hi, v) }
        return hi - lo
    }

    @Test fun roundTripsAnExportedCube() {
        val r = GlbImporter.parse(export(ObjectKind.CUBE))
        assertTrue(r.spec.vertexCount >= 8)
        assertTrue(r.spec.triangleCount >= 12)
        assertFalse(r.reduced)
        assertEquals(GlbImporter.TARGET_SIZE, extent(r.spec, 0), 1e-3f)
    }

    @Test fun placesTheModelOnTheGround() {
        val r = GlbImporter.parse(export(ObjectKind.SPHERE, Transform(Vec3(5f, 7f, -3f), Vec3.ZERO, Vec3(2f, 2f, 2f))))
        var minY = Float.MAX_VALUE; var cx = 0f
        for (i in 0 until r.spec.vertexCount) { minY = minOf(minY, r.spec.positions[i * 3 + 1]); cx += r.spec.positions[i * 3] }
        assertEquals(0f, minY, 1e-4f)
        assertEquals(0f, cx / r.spec.vertexCount, 0.3f)
    }

    @Test fun appliesNodeTransforms() {
        val r = GlbImporter.parse(export(ObjectKind.CUBE, Transform(Vec3.ZERO, Vec3.ZERO, Vec3(4f, 1f, 1f))))
        assertTrue(extent(r.spec, 0) > extent(r.spec, 1) * 3.5f)
    }

    @Test fun readsTheBaseColour() {
        val item = ExportItem("o", Transform(), "k", Primitives.mesh(ObjectKind.CUBE), com.blendra.app.scene.ObjectMaterial(1f, 0f, 0f))
        val r = GlbImporter.parse(GlbExporter.export(listOf(item)))
        assertTrue(r.color != null && r.color!![0] > 0.9f && r.color!![1] < 0.1f)
    }

    @Test fun reducesBigMeshesToTheLimits() {
        val n = 150
        val pos = FloatArray((n + 1) * (n + 1) * 3)
        for (z in 0..n) for (x in 0..n) {
            val i = (z * (n + 1) + x) * 3
            pos[i] = x.toFloat(); pos[i + 1] = ((x * 7 + z * 3) % 5) * 0.1f; pos[i + 2] = z.toFloat()
        }
        val tris = ArrayList<Int>()
        for (z in 0 until n) for (x in 0 until n) {
            val a = z * (n + 1) + x; val b = a + 1; val c = a + n + 1; val d = c + 1
            tris += listOf(a, c, b, b, c, d)
        }
        val big = MeshSpec(pos, tris.toIntArray(), false, true)
        assertTrue(big.triangleCount > CustomMesh.MAX_TRIANGLES)
        val out = GlbImporter.fit(big)
        assertTrue(out.vertexCount <= CustomMesh.MAX_VERTICES)
        assertTrue(out.triangleCount in 1..CustomMesh.MAX_TRIANGLES)
        for (t in out.triangles) assertTrue(t in 0 until out.vertexCount)
    }

    private fun fails(bytes: ByteArray) {
        try { GlbImporter.parse(bytes); fail("expected GlbException") } catch (_: GlbImporter.GlbException) {}
    }

    @Test fun rejectsGarbageAndTruncatedFiles() {
        fails(ByteArray(0))
        fails(ByteArray(64) { 7 })
        val good = export(ObjectKind.CUBE)
        fails(good.copyOf(good.size / 2))
        val broken = good.copyOf()
        broken[4] = 1 // version 1
        fails(broken)
    }

    @Test fun tinyUnitsKeepTheirShape() {
        val tiny = Transform(Vec3.ZERO, Vec3.ZERO, Vec3(0.001f, 0.001f, 0.001f))
        val r = GlbImporter.parse(export(ObjectKind.SPHERE, tiny))
        assertTrue(r.spec.vertexCount > 100)
        assertEquals(GlbImporter.TARGET_SIZE, extent(r.spec, 1), 1e-2f)
    }
}
