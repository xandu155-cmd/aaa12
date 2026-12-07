package br.alertacripto;

/** Resultado de uma consulta de preço. */
public class Quote {
    public String chain = "";
    public String address = "";
    public String symbol = "";
    public String name = "";
    public String image = "";
    public String url = "";
    public double price;
    public double liq;
    public boolean isBase = true;
}
