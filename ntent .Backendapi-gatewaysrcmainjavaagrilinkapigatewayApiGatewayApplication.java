[1mdiff --cc Backend/api-gateway/src/main/java/agrilink/apigateway/ApiGatewayApplication.java[m
[1mindex af5f790,b139619..0000000[m
[1m--- a/Backend/api-gateway/src/main/java/agrilink/apigateway/ApiGatewayApplication.java[m
[1m+++ b/Backend/api-gateway/src/main/java/agrilink/apigateway/ApiGatewayApplication.java[m
[36m@@@ -41,9 -21,12 +39,18 @@@[m [mpublic class ApiGatewayApplication [m
                          .uri("http://localhost:8082"))[m
                  .route("Customer-relations-service", r -> r.path("/api/ms7/**")[m
                          .uri("http://localhost:3007"))[m
[32m++<<<<<<< HEAD[m
[32m +                .route("cooperative-management-service", r -> r.path("/api/ms5/**")[m
[32m +                        .uri("http://localhost:8085"))[m
[32m +[m
[32m++=======[m
[32m+                 .route("user-management-service", r -> r.path("/api/ms1/**")[m
[32m+                         .uri("http://localhost:8083"))[m
[32m+                 //microservice6[m
[32m+                 .route("quality-certification-service", r -> r[m
[32m+                         .path("/api/qualite-agricole/**")[m
[32m+                         .uri("http://localhost:8086"))[m
[32m++>>>>>>> origin/main[m
                  .build();[m
      }[m
  [m
