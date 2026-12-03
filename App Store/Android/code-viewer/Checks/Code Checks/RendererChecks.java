import com.chad.codeviewer.reader.CodeRenderer;

public class RendererChecks {
    private static void require(boolean value) {
        if (!value) throw new AssertionError("Renderer check failed");
    }
    public static void main(String[] args) {
        String code="class Dog\n{\npublic:\n    void bark()\n    {\n        if (true)\n        {\n            // } ignored\n            std::cout << \"<script>\";\n        }\n    }\n};\n";
        String html=CodeRenderer.render(code,false,true,true);
        require(html.contains("class='keyword'>class"));
        require(html.contains("class='comment'>// } ignored"));
        require(html.contains("&lt;script&gt;"));
        require(!html.contains("<script>"));
        require(html.contains("linear-gradient"));
        require(html.contains("border-top-left-radius"));
        require(!CodeRenderer.render(code,true,false,true).contains("linear-gradient"));
        require(CodeRenderer.render(code,true,true,false).contains("&lt;script&gt;"));
        require(!CodeRenderer.render(code,true,true,false).contains("linear-gradient"));
        require(CodeRenderer.render("int x = 12;\n",false,true,true).contains("class='number'>12"));
        System.out.println("10 renderer checks passed.");
    }
}
