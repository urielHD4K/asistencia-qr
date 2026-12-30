package com.urielhernandez.asistenciaqr.config;

import com.amazonaws.serverless.exceptions.ContainerInitializationException;
import com.amazonaws.serverless.proxy.model.AwsProxyResponse;
import com.amazonaws.serverless.proxy.model.HttpApiV2ProxyRequest;
import com.amazonaws.serverless.proxy.spring.SpringBootLambdaContainerHandler;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.urielhernandez.asistenciaqr.AsistenciaQrApplication;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** AWS Lambda entry point that proxies API Gateway HTTP API (v2) events to Spring Boot. */
public class StreamLambdaHandler implements RequestStreamHandler {

  private static final SpringBootLambdaContainerHandler<HttpApiV2ProxyRequest, AwsProxyResponse>
      HANDLER;

  static {
    try {
      HANDLER =
          SpringBootLambdaContainerHandler.getHttpApiV2ProxyHandler(AsistenciaQrApplication.class);
    } catch (ContainerInitializationException e) {
      throw new IllegalStateException("Could not initialize Spring Boot application", e);
    }
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output, Context context)
      throws IOException {
    // Set the MDC here, not only in the servlet filter, so the container's own lines carry it.
    byte[] event = input.readAllBytes();
    MdcRequestFilter.putLambdaContext(event, context);
    try {
      HANDLER.proxyStream(new ByteArrayInputStream(event), output, context);
    } finally {
      MdcRequestFilter.clearLambdaContext();
    }
  }
}
