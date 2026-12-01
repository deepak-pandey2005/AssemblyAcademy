use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use serde::Deserialize;

#[derive(Debug, Deserialize)]
pub struct RegisterEntry {
    pub name64: String,
    pub name32: String,
    pub name16: String,
    #[serde(rename = "nameHigh8")]
    pub name_high8: Option<String>,
    #[serde(rename = "nameLow8")]
    pub name_low8: String,
}

/// Encodes a subset of common 32-bit x86 instructions into hex machine-code bytes
/// for educational disassembly/opcode inspection.
pub fn assemble_preview_hex(line: &str) -> String {
    let clean = line.split(';').next().unwrap_or("").trim();
    if clean.is_empty() {
        return String::new();
    }
    let upper = clean.to_uppercase();
    let mut parts = upper.split_whitespace();
    let opcode = parts.next().unwrap_or("");
    let rest = parts.collect::<Vec<_>>().join(" ");

    match opcode {
        "NOP" => "90".to_string(),
        "RET" => "C3".to_string(),
        "HLT" => "F4".to_string(),
        "PUSH" => match rest.as_str() {
            "EAX" => "50".to_string(),
            "ECX" => "51".to_string(),
            "EDX" => "52".to_string(),
            "EBX" => "53".to_string(),
            "ESP" => "54".to_string(),
            "EBP" => "55".to_string(),
            "ESI" => "56".to_string(),
            "EDI" => "57".to_string(),
            _ => "68 ?? ?? ?? ??".to_string(),
        },
        "POP" => match rest.as_str() {
            "EAX" => "58".to_string(),
            "ECX" => "59".to_string(),
            "EDX" => "5A".to_string(),
            "EBX" => "5B".to_string(),
            "ESP" => "5C".to_string(),
            "EBP" => "5D".to_string(),
            "ESI" => "5E".to_string(),
            "EDI" => "5F".to_string(),
            _ => "8F ??".to_string(),
        },
        "INC" => match rest.as_str() {
            "EAX" => "40".to_string(),
            "ECX" => "41".to_string(),
            "EDX" => "42".to_string(),
            "EBX" => "43".to_string(),
            _ => "FF ??".to_string(),
        },
        "DEC" => match rest.as_str() {
            "EAX" => "48".to_string(),
            "ECX" => "49".to_string(),
            "EDX" => "4A".to_string(),
            "EBX" => "4B".to_string(),
            _ => "FF ??".to_string(),
        },
        "MOV" => "89 / B8 ..".to_string(),
        "ADD" => "01 / 83 ..".to_string(),
        "SUB" => "29 / 83 ..".to_string(),
        "XOR" => "31 ..".to_string(),
        "CMP" => "39 / 3D ..".to_string(),
        "JMP" => "E9 ..".to_string(),
        "CALL" => "E8 ..".to_string(),
        _ => "??".to_string(),
    }
}

pub fn validate_registers_json(json: &str) -> Result<usize, String> {
    let entries: Vec<RegisterEntry> =
        serde_json::from_str(json).map_err(|e| format!("Invalid JSON: {e}"))?;
    Ok(entries.len())
}

#[no_mangle]
pub extern "system" fn Java_com_example_simulator_NativeRustBridge_nativeAssemblePreviewHex<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    line: JString<'local>,
) -> jstring {
    let input: String = env
        .get_string(&line)
        .map(|s| s.into())
        .unwrap_or_default();
    let hex = assemble_preview_hex(&input);
    env.new_string(hex)
        .expect("Couldn't create java string")
        .into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_example_simulator_NativeRustBridge_nativeValidateRegistersJson<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    json: JString<'local>,
) -> jstring {
    let input: String = env
        .get_string(&json)
        .map(|s| s.into())
        .unwrap_or_default();
    let result = match validate_registers_json(&input) {
        Ok(count) => format!("OK:{count}"),
        Err(err) => format!("ERR:{err}"),
    };
    env.new_string(result)
        .expect("Couldn't create java string")
        .into_raw()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn encodes_basic_opcodes() {
        assert_eq!(assemble_preview_hex("NOP ; wait"), "90");
        assert_eq!(assemble_preview_hex("PUSH EAX"), "50");
        assert_eq!(assemble_preview_hex("RET"), "C3");
    }
}
