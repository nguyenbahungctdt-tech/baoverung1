package com.baoverung.app.gis

import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GisShapeType
import com.baoverung.app.data.model.GpsPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * GeoJSON, TopoJSON, and EsriJSON Parser for Forestry GIS.
 * Supports WGS-84 default projection and VN-2000 coordinate reprojection when required.
 */
object GeoJsonParser {

    fun parseGeoJson(file: File, layerId: Long = 0, centralMeridian: Double = 107.75, zoneDegrees: Int = 3): List<GisFeature> {
        val features = mutableListOf<GisFeature>()
        try {
            val content = file.readText()
            val root = JSONObject(content)
            
            val type = root.optString("type", "")
            when {
                type == "FeatureCollection" -> {
                    val featuresArray = root.optJSONArray("features") ?: JSONArray()
                    for (i in 0 until featuresArray.length()) {
                        val featObj = featuresArray.getJSONObject(i)
                        parseFeature(featObj, layerId, features, centralMeridian, zoneDegrees)
                    }
                }
                type == "Feature" -> {
                    parseFeature(root, layerId, features, centralMeridian, zoneDegrees)
                }
                type == "Topology" -> {
                    parseTopoJson(root, layerId, features, centralMeridian, zoneDegrees)
                }
                root.has("features") && root.optJSONArray("features") != null -> {
                    // EsriJSON feature collection
                    val featuresArray = root.getJSONArray("features")
                    for (i in 0 until featuresArray.length()) {
                        val featObj = featuresArray.getJSONObject(i)
                        parseEsriFeature(featObj, layerId, features, centralMeridian, zoneDegrees)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return features
    }

    private fun parseEsriFeature(
        featObj: JSONObject,
        layerId: Long,
        outList: MutableList<GisFeature>,
        cm: Double,
        zd: Int
    ) {
        val geometry = featObj.optJSONObject("geometry") ?: return
        val attributesObj = featObj.optJSONObject("attributes") ?: JSONObject()
        val attrs = mutableMapOf<String, String>()
        attributesObj.keys().forEach { key -> attrs[key] = attributesObj.optString(key) }

        if (geometry.has("x") && geometry.has("y")) {
            val pt = toGpsPoint(geometry.getDouble("x"), geometry.getDouble("y"), cm, zd)
            outList.add(createFeatureObj("esri_${outList.size + 1}", layerId, GisShapeType.POINT, listOf(pt), attrs))
        } else if (geometry.has("rings")) {
            val rings = geometry.getJSONArray("rings")
            for (r in 0 until rings.length()) {
                val ringPts = parseCoordsArray(rings.getJSONArray(r), cm, zd)
                if (ringPts.isNotEmpty()) {
                    outList.add(createFeatureObj("esri_${outList.size + 1}", layerId, GisShapeType.POLYGON, ringPts, attrs))
                }
            }
        } else if (geometry.has("paths")) {
            val paths = geometry.getJSONArray("paths")
            for (p in 0 until paths.length()) {
                val pathPts = parseCoordsArray(paths.getJSONArray(p), cm, zd)
                if (pathPts.isNotEmpty()) {
                    outList.add(createFeatureObj("esri_${outList.size + 1}", layerId, GisShapeType.LINE, pathPts, attrs))
                }
            }
        }
    }

    private fun parseTopoJson(
        root: JSONObject,
        layerId: Long,
        outList: MutableList<GisFeature>,
        cm: Double,
        zd: Int
    ) {
        val arcsArray = root.optJSONArray("arcs") ?: return
        val objectsObj = root.optJSONObject("objects") ?: return

        // Decode arcs
        val decodedArcs = mutableListOf<List<GpsPoint>>()
        for (i in 0 until arcsArray.length()) {
            val arcCoords = arcsArray.getJSONArray(i)
            decodedArcs.add(parseCoordsArray(arcCoords, cm, zd))
        }

        objectsObj.keys().forEach { key ->
            val obj = objectsObj.getJSONObject(key)
            val geometries = if (obj.optString("type") == "GeometryCollection") {
                obj.optJSONArray("geometries") ?: JSONArray()
            } else {
                JSONArray().put(obj)
            }

            for (g in 0 until geometries.length()) {
                val geom = geometries.getJSONObject(g)
                val gType = geom.optString("type", "")
                val props = geom.optJSONObject("properties") ?: JSONObject()
                val attrs = mutableMapOf<String, String>()
                props.keys().forEach { k -> attrs[k] = props.optString(k) }

                if (gType == "Polygon" || gType == "MultiPolygon") {
                    val arcs = geom.optJSONArray("arcs") ?: continue
                    val pts = mutableListOf<GpsPoint>()
                    if (arcs.length() > 0) {
                        val firstRing = arcs.getJSONArray(0)
                        for (a in 0 until firstRing.length()) {
                            val arcIdx = firstRing.getInt(a)
                            val actualIdx = if (arcIdx < 0) -arcIdx - 1 else arcIdx
                            if (actualIdx in decodedArcs.indices) {
                                val arcPts = decodedArcs[actualIdx]
                                pts.addAll(if (arcIdx < 0) arcPts.reversed() else arcPts)
                            }
                        }
                    }
                    if (pts.isNotEmpty()) {
                        outList.add(createFeatureObj("topo_${outList.size + 1}", layerId, GisShapeType.POLYGON, pts, attrs))
                    }
                }
            }
        }
    }

    private fun parseFeature(
        featObj: JSONObject,
        layerId: Long,
        outList: MutableList<GisFeature>,
        cm: Double,
        zd: Int
    ) {
        val geometry = featObj.optJSONObject("geometry") ?: return
        val properties = featObj.optJSONObject("properties") ?: JSONObject()
        
        val attrs = mutableMapOf<String, String>()
        properties.keys().forEach { key ->
            attrs[key] = properties.optString(key)
        }

        val type = geometry.getString("type")
        when (type) {
            "Point" -> {
                val coords = geometry.getJSONArray("coordinates")
                val pt = toGpsPoint(coords.getDouble(0), coords.getDouble(1), cm, zd)
                outList.add(createFeatureObj("geojson_${outList.size + 1}", layerId, GisShapeType.POINT, listOf(pt), attrs))
            }
            "LineString" -> {
                val pts = parseCoordsArray(geometry.getJSONArray("coordinates"), cm, zd)
                outList.add(createFeatureObj("geojson_${outList.size + 1}", layerId, GisShapeType.LINE, pts, attrs))
            }
            "Polygon" -> {
                val rings = geometry.getJSONArray("coordinates")
                if (rings.length() > 0) {
                    val pts = parseCoordsArray(rings.getJSONArray(0), cm, zd)
                    outList.add(createFeatureObj("geojson_${outList.size + 1}", layerId, GisShapeType.POLYGON, pts, attrs))
                }
            }
            "MultiPolygon" -> {
                val polys = geometry.getJSONArray("coordinates")
                for (p in 0 until polys.length()) {
                    val rings = polys.getJSONArray(p)
                    if (rings.length() > 0) {
                        val pts = parseCoordsArray(rings.getJSONArray(0), cm, zd)
                        outList.add(createFeatureObj("geojson_${outList.size + 1}", layerId, GisShapeType.POLYGON, pts, attrs))
                    }
                }
            }
        }
    }

    private fun parseCoordsArray(arr: JSONArray, cm: Double, zd: Int): List<GpsPoint> {
        val list = mutableListOf<GpsPoint>()
        for (i in 0 until arr.length()) {
            val pt = arr.getJSONArray(i)
            list.add(toGpsPoint(pt.getDouble(0), pt.getDouble(1), cm, zd))
        }
        return list
    }

    private fun toGpsPoint(xOrLon: Double, yOrLat: Double, cm: Double, zd: Int): GpsPoint {
        return if (kotlin.math.abs(xOrLon) > 500.0 || kotlin.math.abs(yOrLat) > 500.0) {
            val eX = kotlin.math.min(kotlin.math.abs(xOrLon), kotlin.math.abs(yOrLat))
            val nY = kotlin.math.max(kotlin.math.abs(xOrLon), kotlin.math.abs(yOrLat))
            val (lat, lon) = CoordinateSystemConverter.vn2000ToWgs84(eX, nY, cm, zd)
            GpsPoint(lat, lon)
        } else {
            GpsPoint(yOrLat, xOrLon)
        }
    }

    private fun createFeatureObj(
        id: String,
        layerId: Long,
        type: GisShapeType,
        points: List<GpsPoint>,
        attrs: Map<String, String>
    ): GisFeature {
        var minLat = 90.0; var maxLat = -90.0; var minLon = 180.0; var maxLon = -180.0
        for (p in points) {
            if (p.latitude < minLat) minLat = p.latitude
            if (p.latitude > maxLat) maxLat = p.latitude
            if (p.longitude < minLon) minLon = p.longitude
            if (p.longitude > maxLon) maxLon = p.longitude
        }
        return GisFeature(id, layerId, type, points, attrs, minLat, maxLat, minLon, maxLon)
    }
}
