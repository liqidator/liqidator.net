// Java messages and gRPC stubs generated from contracts/integration/proto (TECHNOLOGY-008). The generated code lands in
// build/, so it is outside the src/*/java scan of verifyPackageLayout.
plugins { id("com.google.protobuf") }

sourceSets { main { proto { srcDir(rootDir.parentFile.resolve("contracts/integration/proto")); include("liqidator/identity/**") } } }

dependencies {
    api(libs.protobuf.java)
    api(libs.grpc.stub)
    api(libs.grpc.protobuf)
}

protobuf {
    protoc { artifact = libs.protobuf.compiler.get().toString() }
    plugins { register("grpc") { artifact = libs.protoc.gen.grpc.java.get().toString() } }
    generateProtoTasks { all().configureEach { plugins { register("grpc") } } }
}
