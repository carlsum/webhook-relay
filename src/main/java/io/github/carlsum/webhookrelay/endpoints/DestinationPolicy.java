package io.github.carlsum.webhookrelay.endpoints;

import io.github.carlsum.webhookrelay.RelayProperties;
import io.github.carlsum.webhookrelay.web.ApiException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Stops webhook URLs from pointing into the server's own network (server-side request forgery).
 *
 * <p>Without this, anyone with an API key could register {@code http://169.254.169.254/...} (a
 * cloud metadata service) or an internal admin URL, and the server would send requests there for
 * them. URLs are checked twice: when registered, for obvious cases like {@code localhost} or a
 * private IP, and again right before every delivery, after resolving the host name, because a
 * name can resolve to a different address later.
 */
@Component
public class DestinationPolicy {

    private final boolean allowLocal;

    @Autowired
    public DestinationPolicy(RelayProperties properties) {
        this(properties.delivery().allowLocalDestinations());
    }

    DestinationPolicy(boolean allowLocal) {
        this.allowLocal = allowLocal;
    }

    /** Checks a URL being registered. */
    public void checkRegistrable(String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw ApiException.badRequest("url is not a valid URL.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !(allowLocal && scheme.equals("http"))) {
            throw ApiException.badRequest(allowLocal ? "url must use http or https." : "url must use https.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw ApiException.badRequest("url must include a host name.");
        }
        if (uri.getUserInfo() != null) {
            throw ApiException.badRequest("url must not contain a user name or password.");
        }
        if (allowLocal) {
            return;
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        InetAddress literal = ipLiteral(host);
        if (lowerHost.equals("localhost") || lowerHost.endsWith(".localhost") || (literal != null && isLocal(literal))) {
            throw ApiException.badRequest("url must not point at a local or private network address.");
        }
    }

    /**
     * Checks a destination right before sending to it, after resolving its host name.
     *
     * @throws DestinationRejectedException if any address the host resolves to is local or private
     * @throws UnknownHostException if the host name does not resolve (worth retrying later)
     */
    public void checkDeliverable(URI uri) throws DestinationRejectedException, UnknownHostException {
        if (allowLocal) {
            return;
        }
        for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
            if (isLocal(address)) {
                throw new DestinationRejectedException(uri.getHost() + " resolves to " + address.getHostAddress()
                        + ", which is a local or private network address.");
            }
        }
    }

    static boolean isLocal(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress() // includes 169.254.169.254, cloud metadata
                || address.isSiteLocalAddress() // 10/8, 172.16/12, 192.168/16
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return first == 0 || (first == 100 && (second & 0xc0) == 64); // 0/8, and 100.64/10 carrier-grade NAT
        }
        return (bytes[0] & 0xfe) == 0xfc; // fc00::/7, IPv6 unique local addresses
    }

    /** The address if {@code host} is an IP literal, without any DNS lookup; otherwise null. */
    private static InetAddress ipLiteral(String host) {
        String bare = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        if (!bare.contains(":") && !bare.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return null;
        }
        try {
            return InetAddress.getByName(bare); // an IP literal is parsed, not looked up
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /** A destination that must never be sent to. Retrying would not help. */
    public static class DestinationRejectedException extends Exception {

        private static final long serialVersionUID = 1L;

        DestinationRejectedException(String message) {
            super(message);
        }
    }
}
