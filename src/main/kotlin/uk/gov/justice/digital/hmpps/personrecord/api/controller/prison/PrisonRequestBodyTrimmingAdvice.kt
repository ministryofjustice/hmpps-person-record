package uk.gov.justice.digital.hmpps.personrecord.api.controller.prison

import org.springframework.core.MethodParameter
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpInputMessage
import org.springframework.http.converter.AbstractJacksonHttpMessageConverter
import org.springframework.http.converter.HttpMessageConverter
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ArrayNode
import tools.jackson.databind.node.NullNode
import tools.jackson.databind.node.ObjectNode
import tools.jackson.databind.node.StringNode
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.lang.reflect.Type

/**
 * Trims leading/trailing whitespace from every string in JSON request bodies and converts blank strings to null,
 * before deserialization and validation, for the Prison API controllers only.
 */
@ControllerAdvice(
  assignableTypes = [
    PrisonAPIAddressesController::class,
    PrisonAPIAliasesController::class,
    PrisonAPIContactsController::class,
    PrisonAPIIdentifiersController::class,
    PrisonAPIReligionController::class,
  ],
)
class PrisonRequestBodyTrimmingAdvice(private val jsonMapper: JsonMapper) : RequestBodyAdviceAdapter() {

  override fun supports(methodParameter: MethodParameter, targetType: Type, converterType: Class<out HttpMessageConverter<*>>): Boolean = AbstractJacksonHttpMessageConverter::class.java.isAssignableFrom(converterType)

  override fun beforeBodyRead(inputMessage: HttpInputMessage, parameter: MethodParameter, targetType: Type, converterType: Class<out HttpMessageConverter<*>>): HttpInputMessage {
    val trimmed = jsonMapper.writeValueAsBytes(jsonMapper.readTree(inputMessage.body).trimStrings())
    return object : HttpInputMessage {
      override fun getBody(): InputStream = ByteArrayInputStream(trimmed)
      override fun getHeaders(): HttpHeaders = inputMessage.headers
    }
  }

  private fun JsonNode.trimStrings(): JsonNode = when (this) {
    is StringNode -> stringValue().trim().let { if (it.isEmpty()) NullNode.instance else StringNode.valueOf(it) }
    is ObjectNode -> apply { propertyNames().toList().forEach { set(it, get(it).trimStrings()) } }
    is ArrayNode -> apply { (0 until size()).forEach { set(it, get(it).trimStrings()) } }
    else -> this
  }
}
