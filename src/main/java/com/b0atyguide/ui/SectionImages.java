// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Fetches the guide's bank setup screenshots, off the event thread. */
@Slf4j
@Singleton
public class SectionImages
{
	private static final String ALLOWED_HOST = "raw.githubusercontent.com";

	private static final int MAX_CACHED = 24;

	private static final long MAX_BYTES = 4L * 1024 * 1024;

	private final OkHttpClient httpClient;

	private final Map<String, BufferedImage> cache =
		new LinkedHashMap<String, BufferedImage>(16, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest)
			{
				return size() > MAX_CACHED;
			}
		};

	private final Map<String, Integer> failures = new LinkedHashMap<>();

	private static final int GIVE_UP = 3;

	private Function<String, String> expectedHash;
	private final Map<String, Pending> pending = new LinkedHashMap<>();
	private long generation;

	private static final class Pending
	{
		private final List<Consumer<BufferedImage>> listeners = new ArrayList<>();
		private Call call;
	}

	@Inject
	SectionImages(OkHttpClient httpClient)
	{
		// The initial host check does not constrain a redirect's destination.
		this.httpClient = httpClient.newBuilder()
			.followRedirects(false).followSslRedirects(false)
			// Ours, not the host application's.
			.connectTimeout(Duration.ofSeconds(15))
			.readTimeout(Duration.ofSeconds(30))
			.callTimeout(Duration.ofSeconds(90))
			.build();
	}

	/** Drop the decoded images and the hashes; the plugin is shutting down. */
	public void clear()
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(this::clear);
			return;
		}
		generation++;
		for (Pending request : pending.values())
		{
			request.call.cancel();
		}
		pending.clear();
		cache.clear();
		failures.clear();
		expectedHash = null;
	}

	/** The hashes recorded when the guide was built. */
	public void setExpectedHashes(Function<String, String> hashes)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> setExpectedHashes(hashes));
			return;
		}
		clear();
		this.expectedHash = hashes;
	}

	/**
	 * Hand the image to {@code onLoaded} on the event thread, now if it is cached and later if it has to be
	 * fetched.
	 */
	public void get(String url, Consumer<BufferedImage> onLoaded)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			SwingUtilities.invokeLater(() -> get(url, onLoaded));
			return;
		}
		// Reject unknown links BEFORE making a request, not after downloading.
		final String hash = expectedHash == null ? null : expectedHash.apply(url);
		if (hash == null || !isAllowed(url))
		{
			return;
		}
		final BufferedImage cached = cache.get(url);
		if (cached != null)
		{
			onLoaded.accept(cached);
			return;
		}
		if (failures.getOrDefault(url, 0) >= GIVE_UP)
		{
			return;
		}

		Pending existing = pending.get(url);
		if (existing != null)
		{
			existing.listeners.add(onLoaded);
			return;
		}
		final long requestedGeneration = generation;
		final Pending request = new Pending();
		request.listeners.add(onLoaded);
		request.call = httpClient.newCall(new Request.Builder().url(url).build());
		pending.put(url, request);
		request.call.enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				// The attempt did not finish.
				log.debug("could not fetch {}", url, e);
				complete(null, false);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				BufferedImage image = null;
				// Whether another attempt could ever do better.
				boolean settled = true;
				try (Response closing = response)
				{
					if (!closing.isSuccessful())
					{
						settled = closing.code() < 500;
						log.debug("{} returned {}", url, closing.code());
					}
					else if (closing.body() == null
						|| closing.body().contentLength() > MAX_BYTES)
					{
						log.debug("{} is larger than the download limit", url);
					}
					else
					{
						final byte[] body = readBounded(closing.body().byteStream(), MAX_BYTES);
						// Hashed before it is decoded, so bytes that do not match are never handed to the image
						// decoder at all.
						if (matchesExpectedHash(url, hash, body))
						{
							image = ImageIO.read(new ByteArrayInputStream(body));
						}
					}
				}
				catch (IOException e)
				{
					// A read that stopped partway through, not a bad link.
					settled = false;
					log.debug("could not read {}", url, e);
				}
				catch (RuntimeException e)
				{
					// ImageIO throws unchecked on some malformed input.
					log.debug("could not decode {}", url, e);
				}

				complete(image, settled);
			}

			private void complete(BufferedImage loaded, boolean settled)
			{
				SwingUtilities.invokeLater(() ->
				{
					// Cancellation races with responses already delivered.
					if (requestedGeneration != generation || pending.get(url) != request)
					{
						return;
					}
					pending.remove(url);
					if (loaded == null)
					{
						// A settled failure is written off in one go; an unfinished one is counted, and the next
						// time the panel asks for this section it tries again.
						failures.merge(url, settled ? GIVE_UP : 1, Integer::sum);
						return;
					}
					failures.remove(url);
					cache.put(url, loaded);
					for (Consumer<BufferedImage> listener : request.listeners)
					{
						listener.accept(loaded);
					}
				});
			}
		});
	}

	private boolean matchesExpectedHash(String url, String expected, byte[] body)
	{
		if (expected == null)
		{
			log.debug("no recorded hash for {}", url);
			return false;
		}
		final String actual = sha256(body);
		if (!expected.equalsIgnoreCase(actual))
		{
			// Worth more than debug: it means the picture behind a link the guide vouched for has been replaced
			// since the build.
			log.warn("image at {} does not match the hash the guide was built with;"
				+ " not displaying it", url);
			return false;
		}
		return true;
	}

	/** Content-Length can be absent or dishonest; bound the bytes actually read. */
	static byte[] readBounded(InputStream input, long limit) throws IOException
	{
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		long total = 0;
		int count;
		while ((count = input.read(buffer, 0,
			(int) Math.min(buffer.length, limit - total + 1))) != -1)
		{
			total += count;
			if (total > limit)
			{
				throw new IOException("Screenshot exceeds download limit");
			}
			output.write(buffer, 0, count);
		}
		return output.toByteArray();
	}

	private static String sha256(byte[] body)
	{
		try
		{
			final byte[] digest = MessageDigest.getInstance("SHA-256").digest(body);
			final StringBuilder hex = new StringBuilder(digest.length * 2);
			for (byte b : digest)
			{
				hex.append(Character.forDigit((b >> 4) & 0xF, 16));
				hex.append(Character.forDigit(b & 0xF, 16));
			}
			return hex.toString();
		}
		catch (NoSuchAlgorithmException e)
		{
			// SHA-256 is required of every Java runtime.
			throw new IllegalStateException(e);
		}
	}

	/** Whether this is a URL we are willing to request. */
	public static boolean isAllowed(String url)
	{
		final HttpUrl parsed = url == null ? null : HttpUrl.parse(url);
		return parsed != null
			&& "https".equals(parsed.scheme())
			&& ALLOWED_HOST.equals(parsed.host());
	}
}
