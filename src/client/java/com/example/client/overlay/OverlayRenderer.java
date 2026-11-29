package com.example.client.overlay;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

import com.example.TemplateMod;
import com.example.client.etherwarp.EtherwarpPlan;
import com.example.client.etherwarp.JungleWaypoints;
import com.example.client.etherwarp.Pos;
import com.example.client.etherwarp.RouteState;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the route overlay in the world (client side only): see {@link OverlayGeometry} for what is drawn.
 *
 * <p>This follows the "Rendering in the World" page of the Fabric 26.2 docs (a filled box drawn through walls
 * with a custom pipeline). Two phases: extraction takes an immutable copy of what to draw from
 * {@link RouteState}; drawing, a little later in the frame, writes it into a staged vertex buffer and draws it.
 * The shapes are thin solid prisms, see {@link WireModel}.
 *
 * <p>Deviation from the docs: the docs free the buffer from a mixin on GameRenderer#close; here it is freed
 * from the CLIENT_STOPPING event instead, which needs no mixin.
 *
 * <p>NOT COMPILED OR RUN yet (the Claude workspace cannot download Gradle). Every call below follows the docs
 * page, but constructor and method signatures were taken from a description of it.
 */
public final class OverlayRenderer {
	private OverlayRenderer() {
	}

	/** Same pipeline as the docs example: vanilla's filled debug box with depth testing removed, so it shows through walls. */
	private static final RenderPipeline PIPELINE = RenderPipelines.register(
			RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
					.withLocation(TemplateMod.id("pipeline/cnm_overlay_through_walls"))
					.withDepthStencilState(Optional.empty())
					.build());

	private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
	private static final Vector3f MODEL_OFFSET = new Vector3f();
	private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

	private static final StagedVertexBuffer STAGED_BUFFER =
			new StagedVertexBuffer(() -> "CNMod overlay buffer", RenderType.SMALL_BUFFER_SIZE);

	/** Safety limit: the staged buffer has a fixed size. A normal route uses well under 10 000 vertices. */
	private static final int MAX_VERTICES = 30_000;

	/** The extracted state. Never modified after creation, only replaced. */
	private static volatile float[] vertices = new float[0];

	private static boolean built = false;
	private static Pos builtA;
	private static Pos builtB;
	private static List<EtherwarpPlan> builtPlans = List.of();
	private static List<Pos> builtWaypoints = List.of();
	private static List<RouteState.Extra> builtExtras = List.of();
	private static List<RouteState.Extra> builtShowAll = List.of();

	public static void register() {
		LevelExtractionEvents.END_EXTRACTION.register(OverlayRenderer::extract);
		LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(OverlayRenderer::renderAndDraw);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> STAGED_BUFFER.close());
	}

	// ---------------------------------------------------------------- extraction

	private static void extract(LevelExtractionContext context) {
		Pos a = RouteState.a;
		Pos b = RouteState.b;
		List<EtherwarpPlan> plans = RouteState.plans;
		List<Pos> waypoints = JungleWaypoints.shown;
		List<RouteState.Extra> extras = RouteState.extras;
		List<RouteState.Extra> showAll = RouteState.showAll;

		// Rebuild only when something changed (plans and waypoints are replaced as a whole, so identity is enough).
		if (built && Objects.equals(a, builtA) && Objects.equals(b, builtB) && plans == builtPlans && waypoints == builtWaypoints
				&& extras == builtExtras && showAll == builtShowAll) {
			return;
		}
		built = true;
		builtA = a;
		builtB = b;
		builtPlans = plans;
		builtWaypoints = waypoints;
		builtExtras = extras;
		builtShowAll = showAll;

		// The main route first, then every extra route (finished /cnm auto routes), in one vertex array.
		float[] all = OverlayGeometry.build(a, b, plans, waypoints).toArray();
		List<RouteState.Extra> drawn = new java.util.ArrayList<>(extras);
		drawn.addAll(showAll);
		for (RouteState.Extra extra : drawn) {
			float[] more = OverlayGeometry.build(extra.a(), extra.b(), extra.plans()).toArray();
			float[] joined = java.util.Arrays.copyOf(all, all.length + more.length);
			System.arraycopy(more, 0, joined, all.length, more.length);
			all = joined;
		}
		vertices = all;
	}

	// ---------------------------------------------------------------- drawing

	private static void renderAndDraw(LevelRenderContext context) {
		float[] data = vertices;
		int vertexCount = data.length / WireModel.STRIDE;
		if (vertexCount == 0 || vertexCount > MAX_VERTICES) {
			return;
		}

		VertexFormat vertexFormat = PIPELINE.getVertexFormatBinding(0);
		Objects.requireNonNull(vertexFormat);
		PrimitiveTopology topology = PIPELINE.getPrimitiveTopology();

		StagedVertexBuffer.Draw drawHandle = STAGED_BUFFER.appendDraw(
				vertexFormat,
				topology,
				topology == PrimitiveTopology.QUADS ? RenderSystem.getProjectionType().vertexSorting() : null);

		// Positions are world coordinates; the PoseStack moves the world so the camera is at the origin.
		PoseStack matrices = context.poseStack();
		Vec3 camera = context.levelState().cameraRenderState.pos;
		matrices.pushPose();
		matrices.translate(-camera.x, -camera.y, -camera.z);

		VertexConsumer consumer = STAGED_BUFFER.getVertexBuilder(drawHandle);
		Matrix4fc pose = matrices.last().pose();
		for (int i = 0; i < vertexCount; i++) {
			int o = i * WireModel.STRIDE;
			consumer.addVertex(pose, data[o], data[o + 1], data[o + 2])
					.setColor(data[o + 3], data[o + 4], data[o + 5], data[o + 6]);
		}
		matrices.popPose();

		STAGED_BUFFER.upload();
		StagedVertexBuffer.ExecuteInfo executeInfo = STAGED_BUFFER.getExecuteInfo(drawHandle);
		if (executeInfo != null) {
			draw(Minecraft.getInstance(), executeInfo);
		}
		STAGED_BUFFER.endFrame();
	}

	private static void draw(Minecraft client, StagedVertexBuffer.ExecuteInfo executeInfo) {
		GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().writeTransform(
				RenderSystem.getModelViewMatrixCopy(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

		RenderTarget mainTarget = client.gameRenderer.mainRenderTarget();
		GpuTextureView colorTextureView = mainTarget.getColorTextureView();
		Objects.requireNonNull(colorTextureView);

		try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
				() -> TemplateMod.MOD_ID + " route overlay",
				colorTextureView,
				Optional.empty(),
				mainTarget.getDepthTextureView(),
				OptionalDouble.empty())) {
			renderPass.setPipeline(PIPELINE);
			RenderSystem.bindDefaultUniforms(renderPass);
			renderPass.setUniform("DynamicTransforms", dynamicTransforms);
			renderPass.setVertexBuffer(0, executeInfo.vertexBuffer().slice());
			renderPass.setIndexBuffer(executeInfo.indexBuffer(), executeInfo.indexType());
			renderPass.drawIndexed(executeInfo.indexCount(), 1, executeInfo.firstIndex(), executeInfo.baseVertex(), 0);
		}
	}
}
