package wiki.asaf.wikisayit.data.commons

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import wiki.asaf.wikisayit.network.ActionApiError

/** `action=upload`'s response envelope — either [upload] (even for a rejected upload) or [error]. */
@Serializable
data class UploadActionResponse(
    val upload: UploadResult? = null,
    val error: ActionApiError? = null,
)

@Serializable
data class UploadResult(
    /** "Success", or a rejection reason such as "Warning" (e.g. a file of that name already exists). */
    val result: String,
    val filename: String? = null,
    val warnings: JsonElement? = null,
) {
    /** The name of the file already on Commons under the requested name, if that's what the upload
     * was warned about. Near misses have their own keys (`exists-normalized`, `page-exists`,
     * `was-deleted`, `duplicate`) and don't count: none of them means this file is there. */
    val existingFilename: String?
        get() = ((warnings as? JsonObject)?.get("exists") as? JsonPrimitive)?.takeIf { it.isString }?.content
}
