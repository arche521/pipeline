package com.pipeline.pose.tools;

import com.pipeline.pose.proto.AvatarPoseBatch;
import com.pipeline.pose.proto.AvatarPoseFrame;
import com.pipeline.pose.proto.JointPose;
import com.pipeline.pose.proto.Quat;
import com.pipeline.pose.proto.Vec3;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public final class PoseWsSmokeClient {

    private PoseWsSmokeClient() {
    }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8765;
        String path = args.length > 2 ? args[2] : "/ws/pose";
        long sessionId = args.length > 3 ? Long.parseLong(args[3]) : 123456L;

        byte[] payload = AvatarPoseBatch.newBuilder()
                .setSessionId(sessionId)
                .setTimestamp(System.currentTimeMillis())
                .setTick(1L)
                .addFrames(AvatarPoseFrame.newBuilder()
                        .setClientId(42L)
                        .setHeadLocal(JointPose.newBuilder()
                                .setPos(Vec3.newBuilder().setX(1.0f).setY(2.0f).setZ(3.0f))
                                .setRot(Quat.newBuilder().setX(0f).setY(0f).setZ(0f).setW(1f))))
                .build()
                .toByteArray();

        CompletableFuture<Void> connected = new CompletableFuture<>();
        WebSocket.Listener listener = new WebSocket.Listener() {
            @Override
            public void onOpen(WebSocket webSocket) {
                connected.complete(null);
                webSocket.request(1);
            }

            @Override
            public void onError(WebSocket webSocket, Throwable error) {
                connected.completeExceptionally(error);
            }
        };

        URI uri = URI.create("ws://" + host + ":" + port + path);
        WebSocket webSocket = HttpClient.newHttpClient()
                .newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .buildAsync(uri, listener)
                .get();

        connected.get();
        webSocket.sendBinary(java.nio.ByteBuffer.wrap(payload), true).join();
        webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();

        System.out.println("sent uri=" + uri + " bytes=" + payload.length + " sessionId=" + sessionId);
    }
}
