package io.suboptimal.buffjson;

import static org.junit.jupiter.api.Assertions.*;

import java.util.stream.Stream;

import com.alibaba.fastjson2.JSONException;
import com.google.protobuf.Message;
import com.google.protobuf.NullValue;
import com.google.protobuf_test_messages.proto3.TestMessagesProto3.TestAllTypesProto3;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.suboptimal.buffjson.proto.TestOneof;

/**
 * Proto3 JSON: at most one member of a oneof may be set in a JSON object
 * (conformance {@code OneofFieldDuplicate}); a {@code null} member means
 * "absent" and does not count ({@code OneofFieldNullFirst/Second}), except for
 * {@code NullValue}/{@code Value} members, which {@code null} sets. Validated
 * on all three decode paths.
 */
class BuffJsonOneofDuplicateTest {

	static Stream<Arguments> decoders() {
		return Stream.of(Arguments.of("codegen", BuffJson.decoder()),
				Arguments.of("typed", BuffJson.decoder().setGeneratedDecoders(false)),
				Arguments.of("reflection", BuffJson.decoder().setGeneratedDecoders(false).setTypedAccessors(false)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("decoders")
	void twoMembersRejected(String path, BuffJsonDecoder decoder) {
		assertDuplicate(decoder, "{\"oneofUint32\": 1, \"oneofString\": \"test\"}", TestAllTypesProto3.class);
		assertDuplicate(decoder, "{\"oneofString\": \"test\", \"oneofNestedMessage\": {}}", TestAllTypesProto3.class);
		assertDuplicate(decoder, "{\"intValue\": 1, \"stringValue\": \"x\"}", TestOneof.class);
		assertDuplicate(decoder, "{\"int_value\": 1, \"messageValue\": {}}", TestOneof.class);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("decoders")
	void sameMemberTwiceRejected(String path, BuffJsonDecoder decoder) {
		assertDuplicate(decoder, "{\"oneofString\": \"a\", \"oneofString\": \"b\"}", TestAllTypesProto3.class);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("decoders")
	void nullMemberIgnored(String path, BuffJsonDecoder decoder) {
		TestAllTypesProto3 first = decoder.decode("{\"oneofUint32\": null, \"oneofString\": \"test\"}",
				TestAllTypesProto3.class);
		assertEquals("test", first.getOneofString());
		TestAllTypesProto3 second = decoder.decode("{\"oneofString\": \"test\", \"oneofUint32\": null}",
				TestAllTypesProto3.class);
		assertEquals("test", second.getOneofString());
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("decoders")
	void nullValueMemberCountsAsSet(String path, BuffJsonDecoder decoder) {
		TestAllTypesProto3 msg = decoder.decode("{\"oneofNullValue\": null}", TestAllTypesProto3.class);
		assertEquals(NullValue.NULL_VALUE, msg.getOneofNullValue());
		assertEquals(TestAllTypesProto3.OneofFieldCase.ONEOF_NULL_VALUE, msg.getOneofFieldCase());
		assertDuplicate(decoder, "{\"oneofNullValue\": null, \"oneofString\": \"x\"}", TestAllTypesProto3.class);
		assertDuplicate(decoder, "{\"oneofString\": \"x\", \"oneofNullValue\": null}", TestAllTypesProto3.class);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("decoders")
	void singleMemberAndOtherFieldsAccepted(String path, BuffJsonDecoder decoder) {
		TestOneof msg = decoder.decode("{\"name\": \"n\", \"intValue\": 0}", TestOneof.class);
		assertEquals(TestOneof.ValueCase.INT_VALUE, msg.getValueCase());
		assertEquals("n", msg.getName());
	}

	private static void assertDuplicate(BuffJsonDecoder decoder, String json, Class<? extends Message> type) {
		Exception e = assertThrows(Exception.class, () -> decoder.decode(json, type), json);
		Throwable t = e;
		while (t != null && !(t instanceof JSONException && t.getMessage().contains("Multiple fields set for oneof"))) {
			t = t.getCause();
		}
		assertNotNull(t, () -> "expected duplicate-oneof error for " + json + ", got " + e);
	}
}
