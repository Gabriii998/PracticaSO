<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Request rejected</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/bootstrap.min.css">
</head>
<body>
<main class="container py-3">
    <div class="alert alert-warning" role="alert">
        The request could not be verified, probably because the page had expired. Please try again.
    </div>
    <a href="${pageContext.request.contextPath}/mvc/prompts">Back to the catalog</a>
</main>
</body>
</html>
